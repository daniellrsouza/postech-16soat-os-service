package com.fiap.tech_challenge_backend.atendimento.adapters.out.messaging;

import com.fiap.tech_challenge_backend.atendimento.application.dto.saga.MensagemSaga;
import com.fiap.tech_challenge_backend.atendimento.application.ports.out.ComandoSagaPublisherPort;
import com.fiap.tech_challenge_backend.atendimento.application.ports.out.DestinoComandoSaga;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** Publisher da saga para testes: guarda os comandos em vez de enviar para o SQS. */
@Component
@ConditionalOnProperty(name = "app.saga.mensageria", havingValue = "memoria")
public class PublicadorSagaEmMemoria implements ComandoSagaPublisherPort {

    public record ComandoEnviado(DestinoComandoSaga destino, MensagemSaga mensagem) {
    }

    private final List<ComandoEnviado> enviados = new CopyOnWriteArrayList<>();

    @Override
    public void enviar(DestinoComandoSaga destino, MensagemSaga comando) {
        enviados.add(new ComandoEnviado(destino, comando));
    }

    public List<ComandoEnviado> enviados() {
        return List.copyOf(enviados);
    }

    public List<ComandoEnviado> enviadosDaOs(Long osId) {
        return enviados.stream().filter(c -> osId.equals(c.mensagem().osId())).toList();
    }

    public void limpar() {
        enviados.clear();
    }
}
