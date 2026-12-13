package com.fiap.tech_challenge_backend.atendimento.domain.saga;

public enum StatusSaga {
    /** Fluxo normal em andamento. */
    ATIVA,
    /** Fluxo terminou com a OS finalizada. */
    CONCLUIDA,
    /** Compensação iniciada; aguarda confirmação de algum participante (ex.: estorno). */
    COMPENSANDO,
    /** Compensação concluída; OS cancelada. */
    COMPENSADA
}
