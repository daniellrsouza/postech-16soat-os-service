package com.fiap.tech_challenge_backend.atendimento.domain.enums;

/**
 * Estados da OS na Fase 4. A ordem importa: o status nunca retrocede
 * ({@link com.fiap.tech_challenge_backend.atendimento.domain.entities.OrdemServico#alterarStatus}).
 * CANCELADA é o estado final das compensações da saga.
 */
public enum StatusOrdemServico {
    RECEBIDA,
    EM_DIAGNOSTICO,
    AGUARDANDO_APROVACAO,
    AGUARDANDO_PAGAMENTO,
    EM_EXECUCAO,
    FINALIZADA,
    ENTREGUE,
    CANCELADA
}
