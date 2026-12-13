package com.fiap.tech_challenge_backend.atendimento.adapters.out.messaging;

import com.fiap.tech_challenge_backend.atendimento.application.dto.saga.MensagemSaga;
import com.fiap.tech_challenge_backend.atendimento.application.ports.out.ComandoSagaPublisherPort;
import com.fiap.tech_challenge_backend.atendimento.application.ports.out.DestinoComandoSaga;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.awspring.cloud.sqs.operations.SqsTemplate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Envia os comandos da saga como JSON puro para a fila SQS do participante (ADR-014).
 * O corpo é serializado aqui (e não pelo conversor do SqsTemplate) para não depender do
 * cabeçalho de tipo Java: cada serviço tem as suas próprias classes de mensagem.
 */
@Component
@ConditionalOnProperty(name = "app.saga.mensageria", havingValue = "sqs", matchIfMissing = true)
public class SqsComandoSagaPublisher implements ComandoSagaPublisherPort {

    private static final Logger log = LoggerFactory.getLogger(SqsComandoSagaPublisher.class);

    private final SqsTemplate sqsTemplate;
    private final ObjectMapper objectMapper;
    private final String filaExecution;
    private final String filaBilling;

    public SqsComandoSagaPublisher(SqsTemplate sqsTemplate,
                                   ObjectMapper objectMapper,
                                   @Value("${app.saga.filas.execution-commands}") String filaExecution,
                                   @Value("${app.saga.filas.billing-commands}") String filaBilling) {
        this.sqsTemplate = sqsTemplate;
        this.objectMapper = objectMapper;
        this.filaExecution = filaExecution;
        this.filaBilling = filaBilling;
    }

    @Override
    public void enviar(DestinoComandoSaga destino, MensagemSaga comando) {
        String fila = destino == DestinoComandoSaga.EXECUTION ? filaExecution : filaBilling;
        String corpo = serializar(comando);
        sqsTemplate.send(to -> {
            to.queue(fila).payload(corpo).header("tipo", comando.tipo());
            if (comando.correlationId() != null) {
                to.header("correlationId", comando.correlationId());
            }
        });
        log.info("Comando da saga enviado | {} -> {} | OS: {} | Saga: {}", comando.tipo(), fila, comando.osId(), comando.sagaId());
    }

    private String serializar(MensagemSaga comando) {
        try {
            return objectMapper.writeValueAsString(comando);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Falha ao serializar comando " + comando.tipo(), e);
        }
    }
}
