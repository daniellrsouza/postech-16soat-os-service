package com.fiap.tech_challenge_backend.atendimento.application.dto.saga;

import com.fiap.tech_challenge_backend.atendimento.domain.saga.EtapaSaga;
import com.fiap.tech_challenge_backend.atendimento.domain.saga.StatusSaga;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public record SagaResponseDTO(
        UUID sagaId,
        Long ordemServicoId,
        EtapaSaga etapa,
        StatusSaga status,
        String correlationId,
        LocalDateTime criadaEm,
        LocalDateTime atualizadaEm,
        List<PassoSagaDTO> passos
) {
}
