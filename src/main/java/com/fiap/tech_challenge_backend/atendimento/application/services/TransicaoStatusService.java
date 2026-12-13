package com.fiap.tech_challenge_backend.atendimento.application.services;

import com.fiap.tech_challenge_backend.atendimento.application.ports.out.OrdemServicoRepositoryPort;
import com.fiap.tech_challenge_backend.atendimento.application.ports.out.OsHistoricoStatusRepositoryPort;
import com.fiap.tech_challenge_backend.atendimento.application.ports.out.TelemetriaAtendimentoPort;
import com.fiap.tech_challenge_backend.atendimento.domain.entities.OrdemServico;
import com.fiap.tech_challenge_backend.atendimento.domain.entities.OsHistoricoStatus;
import com.fiap.tech_challenge_backend.atendimento.domain.enums.StatusOrdemServico;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Aplica uma transição de status à OS e cuida do que acompanha toda mudança: salvar,
 * registrar o histórico, avisar a telemetria (tempo por status) e notificar o cliente.
 * Usado pelo orquestrador da saga e pela alteração manual.
 * Contexto Delimitado: atendimento
 */
@Service
public class TransicaoStatusService {

    private static final Logger log = LoggerFactory.getLogger(TransicaoStatusService.class);

    private final OrdemServicoRepositoryPort ordemServicoRepository;
    private final OsHistoricoStatusRepositoryPort historicoRepository;
    private final OrdemServicoNotificacaoService notificacaoService;
    private final TelemetriaAtendimentoPort telemetria;

    public TransicaoStatusService(OrdemServicoRepositoryPort ordemServicoRepository,
                                  OsHistoricoStatusRepositoryPort historicoRepository,
                                  OrdemServicoNotificacaoService notificacaoService,
                                  TelemetriaAtendimentoPort telemetria) {
        this.ordemServicoRepository = ordemServicoRepository;
        this.historicoRepository = historicoRepository;
        this.notificacaoService = notificacaoService;
        this.telemetria = telemetria;
    }

    /**
     * @param transicao método de domínio que muda o estado da OS (ex.: {@code OrdemServico::finalizar})
     * @param usuarioId quem disparou a mudança; {@code null} quando vem da saga
     */
    public OrdemServico aplicar(OrdemServico os, Consumer<OrdemServico> transicao, UUID usuarioId) {
        StatusOrdemServico anterior = os.getStatus();
        Duration tempoNoAnterior = tempoNoStatus(os, anterior);

        transicao.accept(os);
        OrdemServico salva = ordemServicoRepository.salvar(os);

        StatusOrdemServico novo = salva.getStatus();
        if (anterior == novo) {
            return salva;
        }

        OsHistoricoStatus historico = OsHistoricoStatus.builder()
                .ordemServico(salva)
                .statusOrigem(anterior)
                .statusDestino(novo)
                .usuarioId(usuarioId)
                .build();
        historicoRepository.salvar(historico);
        salva.getHistoricoStatus().add(historico);

        log.info("Status da OS alterado | OS: {} | De: {} | Para: {}", salva.getId(), anterior, novo);
        telemetria.statusAlterado(salva.getId(), anterior, novo, tempoNoAnterior);
        notificar(salva, anterior);
        return salva;
    }

    private void notificar(OrdemServico os, StatusOrdemServico anterior) {
        try {
            notificacaoService.notificarMudancaStatus(os, anterior);
        } catch (RuntimeException e) {
            // E-mail não pode travar a saga: registra e segue.
            log.warn("Falha ao notificar o cliente da OS {}: {}", os.getId(), e.getMessage());
            telemetria.falhaIntegracao("email", "notificacao-status", e);
        }
    }

    /**
     * Tempo que a OS está no status atual: desde a última entrada do histórico que a
     * levou a esse status ou, sem histórico, desde a criação.
     */
    Duration tempoNoStatus(OrdemServico os, StatusOrdemServico statusAtual) {
        LocalDateTime inicio = historicoRepository.buscarPorOrdensServicoOrdenado(List.of(os.getId())).stream()
                .filter(h -> h.getStatusDestino() == statusAtual && h.getDataMudanca() != null)
                .map(OsHistoricoStatus::getDataMudanca)
                .max(Comparator.naturalOrder())
                .orElse(os.getDataCriacao());
        return inicio != null ? Duration.between(inicio, LocalDateTime.now()) : null;
    }
}
