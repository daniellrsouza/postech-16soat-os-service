package com.fiap.tech_challenge_backend.atendimento.domain.saga;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Estado da saga orquestrada de uma OS (ADR-013). Uma saga por OS; o os-service é o
 * orquestrador e guarda aqui em que etapa o fluxo está.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SagaOrdemServico {

    private UUID id;
    private Long ordemServicoId;
    private EtapaSaga etapa;
    private StatusSaga status;
    private String correlationId;
    private LocalDateTime criadaEm;
    private LocalDateTime atualizadaEm;

    public static SagaOrdemServico iniciar(Long ordemServicoId, String correlationId) {
        LocalDateTime agora = LocalDateTime.now();
        return SagaOrdemServico.builder()
                .id(UUID.randomUUID())
                .ordemServicoId(ordemServicoId)
                .etapa(EtapaSaga.DIAGNOSTICO)
                .status(StatusSaga.ATIVA)
                .correlationId(correlationId)
                .criadaEm(agora)
                .atualizadaEm(agora)
                .build();
    }

    public void avancarPara(EtapaSaga novaEtapa) {
        this.etapa = novaEtapa;
        this.atualizadaEm = LocalDateTime.now();
    }

    public void concluir() {
        this.etapa = EtapaSaga.ENCERRADA;
        this.status = StatusSaga.CONCLUIDA;
        this.atualizadaEm = LocalDateTime.now();
    }

    /** Inicia a compensação. Se {@code aguardaConfirmacao}, fica COMPENSANDO até o último participante responder. */
    public void compensar(boolean aguardaConfirmacao) {
        this.etapa = EtapaSaga.ENCERRADA;
        this.status = aguardaConfirmacao ? StatusSaga.COMPENSANDO : StatusSaga.COMPENSADA;
        this.atualizadaEm = LocalDateTime.now();
    }

    public void concluirCompensacao() {
        this.status = StatusSaga.COMPENSADA;
        this.atualizadaEm = LocalDateTime.now();
    }

    public boolean isAtiva() {
        return status == StatusSaga.ATIVA;
    }
}
