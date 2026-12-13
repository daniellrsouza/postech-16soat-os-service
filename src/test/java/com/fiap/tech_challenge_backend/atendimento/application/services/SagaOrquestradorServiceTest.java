package com.fiap.tech_challenge_backend.atendimento.application.services;

import com.fiap.tech_challenge_backend.acesso.application.ports.out.UsuarioRepositoryPort;
import com.fiap.tech_challenge_backend.acesso.domain.entities.Usuario;
import com.fiap.tech_challenge_backend.atendimento.application.dto.OrdemServicoResponseDTO;
import com.fiap.tech_challenge_backend.atendimento.application.dto.saga.MensagemSaga;
import com.fiap.tech_challenge_backend.atendimento.application.dto.saga.PassoSagaDTO;
import com.fiap.tech_challenge_backend.atendimento.application.dto.saga.SagaResponseDTO;
import com.fiap.tech_challenge_backend.atendimento.application.exceptions.OrdemServicoNaoEncontradaException;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

import static com.fiap.tech_challenge_backend.atendimento.application.dto.saga.TiposMensagemSaga.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("SagaOrquestradorService - orquestração e compensação")
class SagaOrquestradorServiceTest {

    @Mock private SagaRepositoryPort sagaRepository;
    @Mock private OrdemServicoRepositoryPort ordemServicoRepository;
    @Mock private ComandoSagaPublisherPort publisher;
    @Mock private TransicaoStatusService transicaoStatus;
    @Mock private OrdemServicoEnriquecimentoService enriquecimento;
    @Mock private UsuarioRepositoryPort usuarioRepository;
    @Mock private TelemetriaAtendimentoPort telemetria;

    private SagaOrquestradorService orquestrador;
    private OrdemServico os;
    private SagaOrdemServico saga;
    private final List<String> comandos = new ArrayList<>();

    @BeforeEach
    void setUp() {
        orquestrador = new SagaOrquestradorService(sagaRepository, ordemServicoRepository, publisher,
                transicaoStatus, enriquecimento, usuarioRepository, telemetria);

        os = OrdemServico.builder()
                .id(202600001L)
                .clienteId(UUID.randomUUID())
                .veiculoId(UUID.randomUUID())
                .queixaCliente("Freio fazendo barulho")
                .dataCriacao(LocalDateTime.now())
                .build();
        saga = SagaOrdemServico.iniciar(os.getId(), "corr-1");

        when(sagaRepository.salvar(any())).thenAnswer(inv -> inv.getArgument(0));
        when(sagaRepository.buscarPorId(saga.getId())).thenReturn(Optional.of(saga));
        when(sagaRepository.buscarPorOrdemServicoId(os.getId())).thenReturn(Optional.of(saga));
        when(sagaRepository.registrarMensagemSeNova(anyString())).thenReturn(true);
        when(ordemServicoRepository.buscarPorId(os.getId())).thenReturn(Optional.of(os));
        when(transicaoStatus.aplicar(any(), any(), any())).thenAnswer(inv -> {
            OrdemServico alvo = inv.getArgument(0);
            Consumer<OrdemServico> transicao = inv.getArgument(1);
            transicao.accept(alvo);
            return alvo;
        });

        Cliente cliente = new Cliente();
        cliente.setId(os.getClienteId());
        cliente.setNome("Maria");
        when(enriquecimento.resolverCliente(os.getClienteId())).thenReturn(cliente);
        when(enriquecimento.resolverEmailCliente(cliente)).thenReturn("maria@email.com");
        when(enriquecimento.montar(any())).thenAnswer(inv -> resposta(inv.getArgument(0)));

        org.mockito.Mockito.doAnswer(inv -> {
            MensagemSaga m = inv.getArgument(1);
            comandos.add(inv.getArgument(0) + ":" + m.tipo());
            return null;
        }).when(publisher).enviar(any(), any());
    }

    private MensagemSaga evento(String tipo, Map<String, Object> dados) {
        return new MensagemSaga(UUID.randomUUID().toString(), tipo, saga.getId(), os.getId(), "corr-1",
                Instant.now(), dados);
    }

    private MensagemSaga evento(String tipo) {
        return evento(tipo, Map.of());
    }

    private static Map<String, Object> dados(Object... pares) {
        Map<String, Object> m = new HashMap<>();
        for (int i = 0; i < pares.length; i += 2) {
            m.put((String) pares[i], pares[i + 1]);
        }
        return m;
    }

    private static OrdemServicoResponseDTO resposta(OrdemServico o) {
        return new OrdemServicoResponseDTO(o.getId(), null, null, null, null, o.getStatus(), o.getValorTotal(),
                o.getValorTotalAcumulado(), o.getQueixaCliente(), null, null, null, null, o.getUrgente(),
                o.getMotivoCancelamento());
    }

    private void levarAteExecucao() {
        orquestrador.processar(evento(DIAGNOSTICO_INICIADO));
        orquestrador.processar(evento(DIAGNOSTICO_CONCLUIDO, dados("itens", List.of(Map.of("tipo", "SERVICO")))));
        orquestrador.processar(evento(ORCAMENTO_GERADO, dados("tipo", "INICIAL", "orcamentoId", "10", "valorTotal", 450)));
        orquestrador.processar(evento(ORCAMENTO_APROVADO, dados("tipo", "INICIAL", "orcamentoId", "10")));
        orquestrador.processar(evento(PAGAMENTO_CONFIRMADO, dados("tipo", "INICIAL", "orcamentoId", "10", "valor", "450.00")));
    }

    @Test
    @DisplayName("iniciar salva a saga e envia IniciarDiagnostico ao execution")
    void iniciarEnviaComandoDeDiagnostico() {
        SagaOrdemServico criada = orquestrador.iniciar(os, "corr-9");

        assertThat(criada.getEtapa()).isEqualTo(EtapaSaga.DIAGNOSTICO);
        assertThat(criada.getStatus()).isEqualTo(StatusSaga.ATIVA);
        ArgumentCaptor<MensagemSaga> captor = ArgumentCaptor.forClass(MensagemSaga.class);
        verify(publisher).enviar(eq(DestinoComandoSaga.EXECUTION), captor.capture());
        assertThat(captor.getValue().tipo()).isEqualTo(INICIAR_DIAGNOSTICO);
        assertThat(captor.getValue().correlationId()).isEqualTo("corr-9");
        assertThat(captor.getValue().dados()).containsEntry("queixaCliente", "Freio fazendo barulho");
        verify(sagaRepository).registrarPasso(criada.getId(), INICIAR_DIAGNOSTICO, "ENVIADO", "EXECUTION");
    }

    @Nested
    @DisplayName("Fluxo feliz")
    class FluxoFeliz {

        @Test
        @DisplayName("percorre diagnóstico, orçamento, pagamento e reparo até FINALIZADA")
        void fluxoCompleto() {
            levarAteExecucao();

            assertThat(os.getStatus()).isEqualTo(StatusOrdemServico.EM_EXECUCAO);
            assertThat(os.getValorTotal()).isEqualByComparingTo("450");
            assertThat(os.getValorTotalAcumulado()).isEqualByComparingTo("450.00");
            assertThat(saga.getEtapa()).isEqualTo(EtapaSaga.REPARO);
            assertThat(comandos).containsExactly("BILLING:" + GERAR_ORCAMENTO, "EXECUTION:" + EXECUTAR_REPARO);

            orquestrador.processar(evento(REPARO_INICIADO, dados("orcamentoId", "10")));
            orquestrador.processar(evento(REPARO_CONCLUIDO));

            assertThat(os.getStatus()).isEqualTo(StatusOrdemServico.FINALIZADA);
            assertThat(saga.getStatus()).isEqualTo(StatusSaga.CONCLUIDA);
            assertThat(saga.getEtapa()).isEqualTo(EtapaSaga.ENCERRADA);
        }

        @Test
        @DisplayName("GerarOrcamento leva tipo, cliente, e-mail e itens do diagnóstico")
        void gerarOrcamentoLevaDadosDoCliente() {
            orquestrador.processar(evento(DIAGNOSTICO_INICIADO));
            List<Map<String, Object>> itens = List.of(Map.of("tipo", "PECA", "itemId", "p1", "quantidade", 2));
            orquestrador.processar(evento(DIAGNOSTICO_CONCLUIDO, dados("itens", itens)));

            ArgumentCaptor<MensagemSaga> captor = ArgumentCaptor.forClass(MensagemSaga.class);
            verify(publisher).enviar(eq(DestinoComandoSaga.BILLING), captor.capture());
            Map<String, Object> d = captor.getValue().dados();
            assertThat(d).containsEntry("tipo", "INICIAL")
                    .containsEntry("emailCliente", "maria@email.com")
                    .containsEntry("nomeCliente", "Maria")
                    .containsEntry("itens", itens);
            assertThat(saga.getEtapa()).isEqualTo(EtapaSaga.ORCAMENTO);
        }

        @Test
        @DisplayName("não envia e-mail no GerarOrcamento quando o cliente não tem e-mail")
        void gerarOrcamentoSemEmail() {
            when(enriquecimento.resolverEmailCliente(any())).thenReturn(null);
            orquestrador.processar(evento(DIAGNOSTICO_INICIADO));
            orquestrador.processar(evento(DIAGNOSTICO_CONCLUIDO));

            ArgumentCaptor<MensagemSaga> captor = ArgumentCaptor.forClass(MensagemSaga.class);
            verify(publisher).enviar(eq(DestinoComandoSaga.BILLING), captor.capture());
            assertThat(captor.getValue().dados()).doesNotContainKey("emailCliente");
        }
    }

    @Nested
    @DisplayName("Orçamento ADICIONAL (sub-saga)")
    class OrcamentoAdicional {

        @Test
        @DisplayName("pedido do execution gera orçamento ADICIONAL no billing")
        void pedidoGeraOrcamentoAdicional() {
            levarAteExecucao();
            comandos.clear();

            orquestrador.processar(evento(ORCAMENTO_ADICIONAL_SOLICITADO, dados("itens", List.of())));
            orquestrador.processar(evento(ORCAMENTO_GERADO, dados("tipo", "ADICIONAL", "orcamentoId", "11", "valorTotal", 80)));
            orquestrador.processar(evento(ORCAMENTO_APROVADO, dados("tipo", "ADICIONAL", "orcamentoId", "11")));

            assertThat(comandos).containsExactly("BILLING:" + GERAR_ORCAMENTO);
            assertThat(os.getStatus()).isEqualTo(StatusOrdemServico.EM_EXECUCAO);
            assertThat(os.getValorTotal()).isEqualByComparingTo("450");
        }

        @Test
        @DisplayName("pagamento do adicional soma valores e libera o execution")
        void pagamentoAdicionalConfirmado() {
            levarAteExecucao();
            comandos.clear();

            orquestrador.processar(evento(PAGAMENTO_CONFIRMADO, dados("tipo", "ADICIONAL", "orcamentoId", "11", "valor", 80)));

            assertThat(os.getValorTotalAcumulado()).isEqualByComparingTo("530");
            assertThat(os.getValorTotal()).isEqualByComparingTo("530");
            ArgumentCaptor<MensagemSaga> captor = ArgumentCaptor.forClass(MensagemSaga.class);
            verify(publisher, org.mockito.Mockito.atLeastOnce()).enviar(eq(DestinoComandoSaga.EXECUTION), captor.capture());
            MensagemSaga resposta = captor.getValue();
            assertThat(resposta.tipo()).isEqualTo(RESPONDER_ORCAMENTO_ADICIONAL);
            assertThat(resposta.dados()).containsEntry("aprovado", true).containsEntry("orcamentoId", "11");
        }

        @Test
        @DisplayName("recusa ou pagamento recusado do adicional não cancela a OS")
        void recusaDoAdicionalNaoCancela() {
            levarAteExecucao();
            comandos.clear();

            orquestrador.processar(evento(ORCAMENTO_RECUSADO, dados("tipo", "ADICIONAL", "orcamentoId", "11")));
            orquestrador.processar(evento(PAGAMENTO_RECUSADO, dados("tipo", "ADICIONAL", "orcamentoId", "12", "motivo", "cartao")));

            assertThat(os.getStatus()).isEqualTo(StatusOrdemServico.EM_EXECUCAO);
            assertThat(saga.getStatus()).isEqualTo(StatusSaga.ATIVA);
            assertThat(comandos).containsExactly("EXECUTION:" + RESPONDER_ORCAMENTO_ADICIONAL,
                    "EXECUTION:" + RESPONDER_ORCAMENTO_ADICIONAL);
        }
    }

    @Nested
    @DisplayName("Compensações")
    class Compensacoes {

        @Test
        @DisplayName("orçamento inicial recusado: cancela execução e a OS")
        void orcamentoInicialRecusado() {
            orquestrador.processar(evento(DIAGNOSTICO_INICIADO));
            orquestrador.processar(evento(DIAGNOSTICO_CONCLUIDO));
            orquestrador.processar(evento(ORCAMENTO_GERADO, dados("tipo", "INICIAL", "valorTotal", 300)));
            comandos.clear();

            orquestrador.processar(evento(ORCAMENTO_RECUSADO, dados("tipo", "INICIAL", "orcamentoId", "10")));

            assertThat(comandos).containsExactly("EXECUTION:" + CANCELAR_EXECUCAO);
            assertThat(os.getStatus()).isEqualTo(StatusOrdemServico.CANCELADA);
            assertThat(os.getMotivoCancelamento()).contains("recusado");
            assertThat(saga.getStatus()).isEqualTo(StatusSaga.COMPENSADA);
            verify(telemetria).sagaCompensada(eq(os.getId()), eq(saga.getId().toString()), anyString());
        }

        @Test
        @DisplayName("pagamento inicial recusado: cancela orçamento, execução e a OS")
        void pagamentoInicialRecusado() {
            orquestrador.processar(evento(DIAGNOSTICO_INICIADO));
            orquestrador.processar(evento(DIAGNOSTICO_CONCLUIDO));
            orquestrador.processar(evento(ORCAMENTO_GERADO, dados("tipo", "INICIAL", "valorTotal", 300)));
            orquestrador.processar(evento(ORCAMENTO_APROVADO, dados("tipo", "INICIAL")));
            comandos.clear();

            orquestrador.processar(evento(PAGAMENTO_RECUSADO, dados("tipo", "INICIAL", "motivo", "cartão recusado")));

            assertThat(comandos).containsExactly("EXECUTION:" + CANCELAR_EXECUCAO, "BILLING:" + CANCELAR_ORCAMENTO);
            assertThat(os.getStatus()).isEqualTo(StatusOrdemServico.CANCELADA);
            assertThat(saga.getStatus()).isEqualTo(StatusSaga.COMPENSADA);
        }

        @Test
        @DisplayName("falha no reparo: cancela execução, estorna e fica COMPENSANDO até o estorno")
        void falhaNoReparoEstorna() {
            levarAteExecucao();
            comandos.clear();

            orquestrador.processar(evento(REPARO_FALHOU, dados("motivo", "peça sem estoque")));

            assertThat(comandos).containsExactly("EXECUTION:" + CANCELAR_EXECUCAO, "BILLING:" + ESTORNAR_PAGAMENTOS);
            assertThat(os.getStatus()).isEqualTo(StatusOrdemServico.CANCELADA);
            assertThat(os.getMotivoCancelamento()).contains("peça sem estoque");
            assertThat(saga.getStatus()).isEqualTo(StatusSaga.COMPENSANDO);

            orquestrador.processar(evento(EXECUCAO_CANCELADA));
            orquestrador.processar(evento(PAGAMENTOS_ESTORNADOS, dados("valor", "450.00")));

            assertThat(saga.getStatus()).isEqualTo(StatusSaga.COMPENSADA);
            assertThat(os.getValorTotalAcumulado()).isEqualByComparingTo("0");
        }
    }

    @Nested
    @DisplayName("Robustez")
    class Robustez {

        @Test
        @DisplayName("mensagem duplicada é ignorada")
        void duplicadaIgnorada() {
            when(sagaRepository.registrarMensagemSeNova("dup")).thenReturn(false);
            orquestrador.processar(new MensagemSaga("dup", DIAGNOSTICO_INICIADO, saga.getId(), os.getId(), null, Instant.now(), null));

            assertThat(os.getStatus()).isEqualTo(StatusOrdemServico.RECEBIDA);
            verify(sagaRepository, never()).registrarPasso(any(), any(), any(), any());
        }

        @Test
        @DisplayName("evento sem saga é ignorado")
        void semSaga() {
            UUID outra = UUID.randomUUID();
            when(sagaRepository.buscarPorId(outra)).thenReturn(Optional.empty());
            when(sagaRepository.buscarPorOrdemServicoId(999L)).thenReturn(Optional.empty());

            orquestrador.processar(new MensagemSaga("x", DIAGNOSTICO_INICIADO, outra, 999L, null, Instant.now(), null));

            verify(ordemServicoRepository, never()).buscarPorId(any());
        }

        @Test
        @DisplayName("localiza a saga pela OS quando o sagaId não vem")
        void localizaPelaOs() {
            orquestrador.processar(new MensagemSaga("y", DIAGNOSTICO_INICIADO, null, os.getId(), null, Instant.now(), null));
            assertThat(os.getStatus()).isEqualTo(StatusOrdemServico.EM_DIAGNOSTICO);
        }

        @Test
        @DisplayName("evento fora de ordem é registrado como IGNORADO sem quebrar")
        void foraDeOrdem() {
            orquestrador.processar(evento(REPARO_CONCLUIDO));

            assertThat(os.getStatus()).isEqualTo(StatusOrdemServico.RECEBIDA);
            verify(sagaRepository).registrarPasso(eq(saga.getId()), eq(REPARO_CONCLUIDO), eq("IGNORADO"), anyString());
        }

        @Test
        @DisplayName("saga concluída ignora novos eventos")
        void sagaConcluidaIgnora() {
            saga.concluir();
            orquestrador.processar(evento(DIAGNOSTICO_INICIADO));

            assertThat(os.getStatus()).isEqualTo(StatusOrdemServico.RECEBIDA);
            verify(sagaRepository).registrarPasso(saga.getId(), DIAGNOSTICO_INICIADO, "IGNORADO", "saga CONCLUIDA");
        }

        @Test
        @DisplayName("tipo desconhecido é registrado como IGNORADO")
        void tipoDesconhecido() {
            orquestrador.processar(evento("AlgoNovo"));
            verify(sagaRepository).registrarPasso(saga.getId(), "AlgoNovo", "IGNORADO", "tipo desconhecido");
        }

        @Test
        @DisplayName("OS da saga inexistente lança exceção (mensagem volta para a fila)")
        void osInexistente() {
            when(ordemServicoRepository.buscarPorId(os.getId())).thenReturn(Optional.empty());
            assertThatThrownBy(() -> orquestrador.processar(evento(DIAGNOSTICO_INICIADO)))
                    .isInstanceOf(OrdemServicoNaoEncontradaException.class);
        }
    }

    @Nested
    @DisplayName("REST: consultar e cancelar")
    class Rest {

        @Test
        @DisplayName("consultar devolve etapa, status e passos")
        void consultar() {
            when(sagaRepository.listarPassos(saga.getId())).thenReturn(
                    List.of(new PassoSagaDTO(INICIAR_DIAGNOSTICO, "ENVIADO", "EXECUTION", LocalDateTime.now())));

            SagaResponseDTO dto = orquestrador.consultar(os.getId());

            assertThat(dto.sagaId()).isEqualTo(saga.getId());
            assertThat(dto.etapa()).isEqualTo(EtapaSaga.DIAGNOSTICO);
            assertThat(dto.passos()).hasSize(1);
        }

        @Test
        @DisplayName("consultar OS sem saga lança 404")
        void consultarSemSaga() {
            when(sagaRepository.buscarPorOrdemServicoId(1L)).thenReturn(Optional.empty());
            assertThatThrownBy(() -> orquestrador.consultar(1L)).isInstanceOf(OrdemServicoNaoEncontradaException.class);
        }

        @Test
        @DisplayName("cancelar em execução estorna pagamentos e registra o usuário")
        void cancelarEmExecucao() {
            levarAteExecucao();
            comandos.clear();
            Usuario func = Usuario.builder().id(UUID.randomUUID()).nome("Func").build();
            when(usuarioRepository.procuraPorEmail(new Email("func@oficina.com"))).thenReturn(Optional.of(func));

            OrdemServicoResponseDTO resp = orquestrador.cancelar(os.getId(), "cliente desistiu", "func@oficina.com");

            assertThat(resp.status()).isEqualTo(StatusOrdemServico.CANCELADA);
            assertThat(resp.motivoCancelamento()).contains("cliente desistiu");
            assertThat(comandos).containsExactly("EXECUTION:" + CANCELAR_EXECUCAO, "BILLING:" + ESTORNAR_PAGAMENTOS);
            assertThat(saga.getStatus()).isEqualTo(StatusSaga.COMPENSANDO);
            verify(transicaoStatus).aplicar(any(), any(), eq(func.getId()));
        }

        @Test
        @DisplayName("cancelar aguardando aprovação cancela o orçamento aberto")
        void cancelarAguardandoAprovacao() {
            orquestrador.processar(evento(DIAGNOSTICO_INICIADO));
            orquestrador.processar(evento(DIAGNOSTICO_CONCLUIDO));
            orquestrador.processar(evento(ORCAMENTO_GERADO, dados("tipo", "INICIAL", "valorTotal", 300)));
            comandos.clear();

            orquestrador.cancelar(os.getId(), null, null);

            assertThat(comandos).containsExactly("EXECUTION:" + CANCELAR_EXECUCAO, "BILLING:" + CANCELAR_ORCAMENTO);
            assertThat(os.getMotivoCancelamento()).contains("sem motivo informado");
            assertThat(saga.getStatus()).isEqualTo(StatusSaga.COMPENSADA);
        }

        @Test
        @DisplayName("não cancela saga encerrada")
        void naoCancelaEncerrada() {
            saga.concluir();
            assertThatThrownBy(() -> orquestrador.cancelar(os.getId(), "x", null))
                    .isInstanceOf(OrdemServicoStatusException.class);
        }

        @Test
        @DisplayName("cancelar OS inexistente lança 404")
        void cancelarInexistente() {
            when(ordemServicoRepository.buscarPorId(5L)).thenReturn(Optional.empty());
            assertThatThrownBy(() -> orquestrador.cancelar(5L, "x", null))
                    .isInstanceOf(OrdemServicoNaoEncontradaException.class);
        }
    }

    @Test
    @DisplayName("MensagemSaga: helpers leem dados com segurança")
    void helpersDaMensagem() {
        MensagemSaga m = new MensagemSaga("1", "T", null, 1L, null, null, null);
        assertThat(m.dados()).isEmpty();
        assertThat(m.texto("x")).isNull();
        assertThat(m.valor("x")).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(m.itens()).isEmpty();
        assertThat(m.isOrcamentoAdicional()).isFalse();

        MensagemSaga n = new MensagemSaga("1", "T", null, 1L, null, null,
                Map.of("valor", new BigDecimal("1.50"), "tipo", "ADICIONAL"));
        assertThat(n.valor("valor")).isEqualByComparingTo("1.50");
        assertThat(n.isOrcamentoAdicional()).isTrue();
    }
}
