package com.fiap.tech_challenge_backend.atendimento.application.ports.out;

import com.fiap.tech_challenge_backend.atendimento.application.dto.saga.MensagemSaga;

/** Envia comandos da saga para a fila do participante (SQS). */
public interface ComandoSagaPublisherPort {

    void enviar(DestinoComandoSaga destino, MensagemSaga comando);
}
