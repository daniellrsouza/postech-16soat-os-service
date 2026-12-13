package com.fiap.tech_challenge_backend.atendimento.application.ports.in;

import com.fiap.tech_challenge_backend.atendimento.application.dto.saga.MensagemSaga;

/** Entrada dos eventos dos participantes no orquestrador. */
public interface ProcessarEventoSagaUseCase {

    void processar(MensagemSaga evento);
}
