package com.fiap.tech_challenge_backend.atendimento.adapters.in.messaging;

import com.fiap.tech_challenge_backend.atendimento.application.dto.saga.MensagemSaga;
import com.fiap.tech_challenge_backend.atendimento.application.ports.in.ProcessarEventoSagaUseCase;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.awspring.cloud.sqs.annotation.SqsListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Consome a fila {@code os-saga-events}, assinante dos tópicos SNS de execution e billing
 * com raw message delivery. Erro de processamento devolve a mensagem para a fila (nova
 * tentativa) e, depois do limite da redrive policy, ela vai para a DLQ.
 */
@Component
@ConditionalOnProperty(name = "app.saga.mensageria", havingValue = "sqs", matchIfMissing = true)
public class SagaEventosListener {

    private static final Logger log = LoggerFactory.getLogger(SagaEventosListener.class);

    private final ProcessarEventoSagaUseCase processarEvento;
    private final ObjectMapper objectMapper;

    public SagaEventosListener(ProcessarEventoSagaUseCase processarEvento, ObjectMapper objectMapper) {
        this.processarEvento = processarEvento;
        this.objectMapper = objectMapper;
    }

    @SqsListener("${app.saga.filas.os-saga-events}")
    public void receber(String corpo) throws Exception {
        MensagemSaga evento = objectMapper.readValue(corpo, MensagemSaga.class);
        if (evento.correlationId() != null) {
            MDC.put("correlationId", evento.correlationId());
        }
        try {
            log.info("Evento da saga recebido | {} | OS: {} | Saga: {}", evento.tipo(), evento.osId(), evento.sagaId());
            processarEvento.processar(evento);
        } finally {
            MDC.remove("correlationId");
        }
    }
}
