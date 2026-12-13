package com.fiap.tech_challenge_backend.atendimento.application.services;

import com.fiap.tech_challenge_backend.acesso.application.ports.out.UsuarioRepositoryPort;
import com.fiap.tech_challenge_backend.acesso.domain.entities.Usuario;
import com.fiap.tech_challenge_backend.atendimento.application.dto.OrdemServicoResponseDTO;
import com.fiap.tech_challenge_backend.atendimento.application.dto.saga.MensagemSaga;
import com.fiap.tech_challenge_backend.atendimento.application.dto.saga.SagaResponseDTO;
import com.fiap.tech_challenge_backend.atendimento.application.exceptions.OrdemServicoNaoEncontradaException;
import com.fiap.tech_challenge_backend.atendimento.application.ports.in.GerenciarSagaUseCase;
import com.fiap.tech_challenge_backend.atendimento.application.ports.in.ProcessarEventoSagaUseCase;
import com.fiap.tech_challenge_backend.atendimento.application.ports.out.ComandoSagaPublisherPort;
import com.fiap.tech_challenge_backend.atendimento.application.ports.out.DestinoComandoSaga;
import com.fiap.tech_challenge_backend.atendimento.application.ports.out.OrdemServicoRepositoryPort;
import com.fiap.tech_challenge_backend.atendimento.application.ports.out.SagaRepositoryPort;
import com.fiap.tech_challenge_backend.atendimento.application.ports.out.TelemetriaAtendimentoPort;
import com.fiap.tech_challenge_backend.atendimento.domain.entities.OrdemServico;
import com.fiap.tech_challenge_backend.atendimento.domain.enums.StatusOrdemServico;
import com.fiap.tech_challenge_backend.atendimento.domain.exceptions.OrdemServicoStatusException;
import com.fiap.tech_challenge_backend.atendimento.domain.saga.EtapaSaga;
import com.fiap.tech_challenge_backend.atendimento.domain.saga.SagaOrdemServico;
import com.fiap.tech_challenge_backend.atendimento.domain.saga.StatusSaga;
import com.fiap.tech_challenge_backend.cadastro.domain.entities.Cliente;
import com.fiap.tech_challenge_backend.shared.domain.valueobjects.Email;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static com.fiap.tech_challenge_backend.atendimento.application.dto.saga.TiposMensagemSaga.*;

/**
 * Orquestrador da saga da OS (ADR-013, contratos em SAGA_CONTRATOS.md).
 * Mantém o estado da saga no banco do os-service, aplica as transições de status da OS e
 * envia comandos/compensações para execution-service e billing-service via SQS.
 * Contexto Delimitado: atendimento
 */
@Service
public class SagaOrquestradorService implements ProcessarEventoSagaUseCase, GerenciarSagaUseCase {

    private static final Logger log = LoggerFactory.getLogger(SagaOrquestradorService.class);

    static final String ENVIADO = "ENVIADO";
    static final String RECEBIDO = "RECEBIDO";
    static final String IGNORADO = "IGNORADO";

    private final SagaRepositoryPort sagaRepository;
    private final OrdemServicoRepositoryPort ordemServicoRepository;
    private final ComandoSagaPublisherPort publisher;
    private final TransicaoStatusService transicaoStatus;
    private final OrdemServicoEnriquecimentoService enriquecimento;
    private final UsuarioRepositoryPort usuarioRepository;
    private final TelemetriaAtendimentoPort telemetria;

    public SagaOrquestradorService(SagaRepositoryPort sagaRepository,
                                   OrdemServicoRepositoryPort ordemServicoRepository,
                                   ComandoSagaPublisherPort publisher,
                                   TransicaoStatusService transicaoStatus,
                                   OrdemServicoEnriquecimentoService enriquecimento,
                                   UsuarioRepositoryPort usuarioRepository,
                                   TelemetriaAtendimentoPort telemetria) {
        this.sagaRepository = sagaRepository;
        this.ordemServicoRepository = ordemServicoRepository;
        this.publisher = publisher;
        this.transicaoStatus = transicaoStatus;
        this.enriquecimento = enriquecimento;
        this.usuarioRepository = usuarioRepository;
        this.telemetria = telemetria;
    }

    // ------------------------------------------------------------------
    // Início: chamado na abertura da OS, na mesma transação
    // ------------------------------------------------------------------

    public SagaOrdemServico iniciar(OrdemServico os, String correlationId) {
        SagaOrdemServico saga = sagaRepository.salvar(SagaOrdemServico.iniciar(os.getId(), correlationId));
        Map<String, Object> dados = new HashMap<>();
        dados.put("clienteId", os.getClienteId().toString());
        dados.put("veiculoId", os.getVeiculoId().toString());
        dados.put("queixaCliente", os.getQueixaCliente());
        dados.put("urgente", Boolean.TRUE.equals(os.getUrgente()));
        enviar(saga, DestinoComandoSaga.EXECUTION, INICIAR_DIAGNOSTICO, dados);
        log.info("Saga iniciada | OS: {} | Saga: {}", os.getId(), saga.getId());
        return saga;
    }

    // ------------------------------------------------------------------
    // Eventos dos participantes
    // ------------------------------------------------------------------

    @Override
    @Transactional
    public void processar(MensagemSaga evento) {
        if (evento.messageId() != null && !sagaRepository.registrarMensagemSeNova(evento.messageId())) {
            log.info("Mensagem duplicada ignorada | Tipo: {} | MessageId: {}", evento.tipo(), evento.messageId());
            return;
        }

        SagaOrdemServico saga = buscarSaga(evento);
        if (saga == null) {
            log.warn("Evento {} sem saga correspondente (OS {}). Ignorado.", evento.tipo(), evento.osId());
            return;
        }

        registrar(saga, evento.tipo(), RECEBIDO, resumo(evento));

        if (!saga.isAtiva() && !aceitaForaDeAtiva(saga, evento)) {
            registrar(saga, evento.tipo(), IGNORADO, "saga " + saga.getStatus());
            return;
        }

        OrdemServico os = ordemServicoRepository.buscarPorId(saga.getOrdemServicoId())
                .orElseThrow(() -> new OrdemServicoNaoEncontradaException(
                        "Ordem de serviço da saga não encontrada: " + saga.getOrdemServicoId()));

        try {
            tratar(saga, os, evento);
        } catch (OrdemServicoStatusException e) {
            // Evento fora de ordem para o estado atual: não reprocessar (iria para a DLQ à toa).
            log.warn("Evento {} incompatível com a OS {} em {}: {}", evento.tipo(), os.getId(), os.getStatus(), e.getMessage());
            registrar(saga, evento.tipo(), IGNORADO, e.getMessage());
            return;
        }
        sagaRepository.salvar(saga);
    }

    private void tratar(SagaOrdemServico saga, OrdemServico os, MensagemSaga evento) {
        switch (evento.tipo()) {
            case DIAGNOSTICO_INICIADO -> aplicar(os, OrdemServico::iniciarDiagnostico);

            case DIAGNOSTICO_CONCLUIDO -> {
                gerarOrcamento(saga, os, "INICIAL", evento);
                saga.avancarPara(EtapaSaga.ORCAMENTO);
            }

            case ORCAMENTO_GERADO -> {
                if (!evento.isOrcamentoAdicional()) {
                    BigDecimal valor = evento.valor("valorTotal");
                    aplicar(os, o -> o.registrarOrcamentoInicial(valor));
                }
            }

            case ORCAMENTO_APROVADO -> {
                if (!evento.isOrcamentoAdicional()) {
                    aplicar(os, OrdemServico::registrarAprovacaoOrcamento);
                    saga.avancarPara(EtapaSaga.PAGAMENTO);
                }
            }

            case ORCAMENTO_RECUSADO -> {
                if (evento.isOrcamentoAdicional()) {
                    responderAdicional(saga, evento, false);
                } else {
                    compensar(saga, os, "Orçamento inicial recusado pelo cliente", false, false);
                }
            }

            case PAGAMENTO_CONFIRMADO -> {
                BigDecimal valor = evento.valor("valor");
                if (evento.isOrcamentoAdicional()) {
                    aplicar(os, o -> o.registrarPagamentoAdicional(valor));
                    responderAdicional(saga, evento, true);
                } else {
                    aplicar(os, o -> o.registrarPagamentoInicial(valor));
                    enviar(saga, DestinoComandoSaga.EXECUTION, EXECUTAR_REPARO,
                            Map.of("orcamentoId", evento.texto("orcamentoId")));
                    saga.avancarPara(EtapaSaga.REPARO);
                }
            }

            case PAGAMENTO_RECUSADO -> {
                if (evento.isOrcamentoAdicional()) {
                    responderAdicional(saga, evento, false);
                } else {
                    compensar(saga, os, "Pagamento recusado: " + evento.texto("motivo"), true, false);
                }
            }

            case ORCAMENTO_ADICIONAL_SOLICITADO -> gerarOrcamento(saga, os, "ADICIONAL", evento);

            case REPARO_INICIADO -> log.info("Reparo iniciado | OS: {}", os.getId());

            case REPARO_FALHOU -> compensar(saga, os, "Falha no reparo: " + evento.texto("motivo"), false, true);

            case REPARO_CONCLUIDO -> {
                aplicar(os, OrdemServico::finalizar);
                saga.concluir();
            }

            case PAGAMENTOS_ESTORNADOS -> {
                BigDecimal valor = evento.valor("valor");
                aplicar(os, o -> o.registrarEstorno(valor));
                if (saga.getStatus() == StatusSaga.COMPENSANDO) {
                    saga.concluirCompensacao();
                }
            }

            case EXECUCAO_CANCELADA, ORCAMENTO_CANCELADO ->
                    log.info("Compensação confirmada | {} | OS: {}", evento.tipo(), os.getId());

            default -> {
                log.warn("Tipo de evento desconhecido: {}", evento.tipo());
                registrar(saga, evento.tipo(), IGNORADO, "tipo desconhecido");
            }
        }
    }

    /** Depois de encerrada, a saga ainda aceita as confirmações das compensações. */
    private boolean aceitaForaDeAtiva(SagaOrdemServico saga, MensagemSaga evento) {
        if (saga.getStatus() == StatusSaga.CONCLUIDA) {
            return false;
        }
        return switch (evento.tipo()) {
            case PAGAMENTOS_ESTORNADOS, EXECUCAO_CANCELADA, ORCAMENTO_CANCELADO -> true;
            default -> false;
        };
    }

    // ------------------------------------------------------------------
    // Compensação
    // ------------------------------------------------------------------

    /**
     * @param cancelarOrcamento envia {@code CancelarOrcamento} ao billing (cobrança aberta)
     * @param estornar          envia {@code EstornarPagamentos} e fica COMPENSANDO até o estorno
     */
    private void compensar(SagaOrdemServico saga, OrdemServico os, String motivo,
                           boolean cancelarOrcamento, boolean estornar) {
        enviar(saga, DestinoComandoSaga.EXECUTION, CANCELAR_EXECUCAO, Map.of("motivo", motivo));
        if (cancelarOrcamento) {
            enviar(saga, DestinoComandoSaga.BILLING, CANCELAR_ORCAMENTO, Map.of("motivo", motivo));
        }
        if (estornar) {
            enviar(saga, DestinoComandoSaga.BILLING, ESTORNAR_PAGAMENTOS, Map.of("motivo", motivo));
        }
        if (os.getStatus() != StatusOrdemServico.CANCELADA) {
            aplicar(os, o -> o.cancelar(motivo));
        }
        saga.compensar(estornar);
        telemetria.sagaCompensada(os.getId(), saga.getId().toString(), motivo);
        log.warn("Saga compensada | OS: {} | Motivo: {}", os.getId(), motivo);
    }

    // ------------------------------------------------------------------
    // REST: consultar e cancelar
    // ------------------------------------------------------------------

    @Override
    @Transactional(readOnly = true)
    public SagaResponseDTO consultar(Long ordemServicoId) {
        SagaOrdemServico saga = sagaRepository.buscarPorOrdemServicoId(ordemServicoId)
                .orElseThrow(() -> new OrdemServicoNaoEncontradaException(
                        "Saga não encontrada para a OS: " + ordemServicoId));
        return new SagaResponseDTO(saga.getId(), saga.getOrdemServicoId(), saga.getEtapa(), saga.getStatus(),
                saga.getCorrelationId(), saga.getCriadaEm(), saga.getAtualizadaEm(),
                sagaRepository.listarPassos(saga.getId()));
    }

    @Override
    @Transactional
    public OrdemServicoResponseDTO cancelar(Long ordemServicoId, String motivo, String usuarioEmail) {
        OrdemServico os = ordemServicoRepository.buscarPorId(ordemServicoId)
                .orElseThrow(() -> new OrdemServicoNaoEncontradaException(
                        "Ordem de serviço não encontrada: " + ordemServicoId));
        SagaOrdemServico saga = sagaRepository.buscarPorOrdemServicoId(ordemServicoId)
                .orElseThrow(() -> new OrdemServicoNaoEncontradaException(
                        "Saga não encontrada para a OS: " + ordemServicoId));
        if (!saga.isAtiva()) {
            throw new OrdemServicoStatusException("A saga da OS já está encerrada: " + saga.getStatus());
        }

        String motivoFinal = "Cancelada pelo funcionário: " + (motivo != null && !motivo.isBlank() ? motivo : "sem motivo informado");
        UUID usuarioId = usuarioEmail != null
                ? usuarioRepository.procuraPorEmail(new Email(usuarioEmail)).map(Usuario::getId).orElse(null)
                : null;
        registrar(saga, "CancelamentoManual", RECEBIDO, motivoFinal);

        boolean pago = os.getStatus() == StatusOrdemServico.EM_EXECUCAO;
        boolean cobrancaAberta = os.getStatus() == StatusOrdemServico.AGUARDANDO_APROVACAO
                || os.getStatus() == StatusOrdemServico.AGUARDANDO_PAGAMENTO;
        // Cancela a OS registrando quem cancelou; a compensação não repete a transição.
        os = transicaoStatus.aplicar(os, o -> o.cancelar(motivoFinal), usuarioId);
        compensar(saga, os, motivoFinal, cobrancaAberta, pago);
        sagaRepository.salvar(saga);
        return enriquecimento.montar(os);
    }

    // ------------------------------------------------------------------
    // Auxiliares
    // ------------------------------------------------------------------

    private void gerarOrcamento(SagaOrdemServico saga, OrdemServico os, String tipo, MensagemSaga evento) {
        Cliente cliente = enriquecimento.resolverCliente(os.getClienteId());
        Map<String, Object> dados = new HashMap<>();
        dados.put("tipo", tipo);
        dados.put("clienteId", os.getClienteId().toString());
        dados.put("nomeCliente", cliente.getNome());
        String email = enriquecimento.resolverEmailCliente(cliente);
        if (email != null) {
            dados.put("emailCliente", email);
        }
        dados.put("itens", evento.itens());
        enviar(saga, DestinoComandoSaga.BILLING, GERAR_ORCAMENTO, dados);
    }

    private void responderAdicional(SagaOrdemServico saga, MensagemSaga evento, boolean aprovado) {
        enviar(saga, DestinoComandoSaga.EXECUTION, RESPONDER_ORCAMENTO_ADICIONAL,
                Map.of("orcamentoId", String.valueOf(evento.texto("orcamentoId")), "aprovado", aprovado));
    }

    private void aplicar(OrdemServico os, java.util.function.Consumer<OrdemServico> transicao) {
        transicaoStatus.aplicar(os, transicao, null);
    }

    private void enviar(SagaOrdemServico saga, DestinoComandoSaga destino, String tipo, Map<String, Object> dados) {
        MensagemSaga comando = MensagemSaga.comando(tipo, saga, dados);
        publisher.enviar(destino, comando);
        registrar(saga, tipo, ENVIADO, destino.name());
    }

    private void registrar(SagaOrdemServico saga, String tipo, String direcao, String detalhe) {
        sagaRepository.registrarPasso(saga.getId(), tipo, direcao, detalhe);
        telemetria.passoSaga(saga.getOrdemServicoId(), saga.getId().toString(), tipo, direcao);
    }

    private SagaOrdemServico buscarSaga(MensagemSaga evento) {
        if (evento.sagaId() != null) {
            var porId = sagaRepository.buscarPorId(evento.sagaId());
            if (porId.isPresent()) {
                return porId.get();
            }
        }
        return evento.osId() != null ? sagaRepository.buscarPorOrdemServicoId(evento.osId()).orElse(null) : null;
    }

    private String resumo(MensagemSaga evento) {
        Object orcamento = evento.dados().get("orcamentoId");
        Object motivo = evento.dados().get("motivo");
        StringBuilder sb = new StringBuilder();
        if (evento.texto("tipo") != null) {
            sb.append("tipo=").append(evento.texto("tipo")).append(' ');
        }
        if (orcamento != null) {
            sb.append("orcamento=").append(orcamento).append(' ');
        }
        if (motivo != null) {
            sb.append("motivo=").append(motivo);
        }
        return sb.toString().trim();
    }
}
