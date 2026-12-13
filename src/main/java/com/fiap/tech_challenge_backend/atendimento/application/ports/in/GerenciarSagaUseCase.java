package com.fiap.tech_challenge_backend.atendimento.application.ports.in;

import com.fiap.tech_challenge_backend.atendimento.application.dto.OrdemServicoResponseDTO;
import com.fiap.tech_challenge_backend.atendimento.application.dto.saga.SagaResponseDTO;

/** Operações REST sobre a saga: consultar o andamento e cancelar a OS (compensação manual). */
public interface GerenciarSagaUseCase {

    SagaResponseDTO consultar(Long ordemServicoId);

    OrdemServicoResponseDTO cancelar(Long ordemServicoId, String motivo, String usuarioEmail);
}
