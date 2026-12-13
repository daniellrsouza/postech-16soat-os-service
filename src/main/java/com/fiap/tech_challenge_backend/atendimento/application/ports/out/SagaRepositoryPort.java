package com.fiap.tech_challenge_backend.atendimento.application.ports.out;

import com.fiap.tech_challenge_backend.atendimento.application.dto.saga.PassoSagaDTO;
import com.fiap.tech_challenge_backend.atendimento.domain.saga.SagaOrdemServico;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SagaRepositoryPort {

    SagaOrdemServico salvar(SagaOrdemServico saga);

    Optional<SagaOrdemServico> buscarPorId(UUID sagaId);

    Optional<SagaOrdemServico> buscarPorOrdemServicoId(Long ordemServicoId);

    void registrarPasso(UUID sagaId, String tipoMensagem, String direcao, String detalhe);

    List<PassoSagaDTO> listarPassos(UUID sagaId);

    /**
     * Idempotência: registra o messageId e devolve {@code true} se é a primeira vez que a
     * mensagem chega (entrega SQS é at-least-once).
     */
    boolean registrarMensagemSeNova(String messageId);
}
