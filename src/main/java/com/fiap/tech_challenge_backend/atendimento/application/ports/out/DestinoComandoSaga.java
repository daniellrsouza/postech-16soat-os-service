package com.fiap.tech_challenge_backend.atendimento.application.ports.out;

/** Participante que executa um comando da saga (cada um tem sua fila SQS). */
public enum DestinoComandoSaga {
    EXECUTION,
    BILLING
}
