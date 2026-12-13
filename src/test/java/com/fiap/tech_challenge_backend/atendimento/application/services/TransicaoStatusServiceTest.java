package com.fiap.tech_challenge_backend.atendimento.application.services;

import com.fiap.tech_challenge_backend.atendimento.application.ports.out.OrdemServicoRepositoryPort;
import com.fiap.tech_challenge_backend.atendimento.application.ports.out.OsHistoricoStatusRepositoryPort;
import com.fiap.tech_challenge_backend.atendimento.application.ports.out.TelemetriaAtendimentoPort;
import com.fiap.tech_challenge_backend.atendimento.domain.entities.OrdemServico;
import com.fiap.tech_challenge_backend.atendimento.domain.entities.OsHistoricoStatus;
import com.fiap.tech_challenge_backend.atendimento.domain.enums.StatusOrdemServico;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("TransicaoStatusService")
class TransicaoStatusServiceTest {

    @Mock private OrdemServicoRepositoryPort repository;
    @Mock private OsHistoricoStatusRepositoryPort historico;
    @Mock private OrdemServicoNotificacaoService notificacao;
    @Mock private TelemetriaAtendimentoPort telemetria;

    private TransicaoStatusService service;
    private OrdemServico os;

    @BeforeEach
    void setUp() {
        service = new TransicaoStatusService(repository, historico, notificacao, telemetria);
        os = OrdemServico.builder().id(1L).clienteId(UUID.randomUUID()).veiculoId(UUID.randomUUID())
                .queixaCliente("q").dataCriacao(LocalDateTime.now().minusHours(2)).build();
        lenient().when(repository.salvar(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    @DisplayName("salva, registra histórico, mede tempo e notifica")
    void aplicaTransicao() {
        UUID usuario = UUID.randomUUID();
        when(historico.buscarPorOrdensServicoOrdenado(anyList())).thenReturn(List.of());

        OrdemServico salva = service.aplicar(os, OrdemServico::iniciarDiagnostico, usuario);

        assertThat(salva.getStatus()).isEqualTo(StatusOrdemServico.EM_DIAGNOSTICO);
        ArgumentCaptor<OsHistoricoStatus> captor = ArgumentCaptor.forClass(OsHistoricoStatus.class);
        verify(historico).salvar(captor.capture());
        assertThat(captor.getValue().getStatusOrigem()).isEqualTo(StatusOrdemServico.RECEBIDA);
        assertThat(captor.getValue().getUsuarioId()).isEqualTo(usuario);
        assertThat(salva.getHistoricoStatus()).hasSize(1);
        ArgumentCaptor<Duration> tempo = ArgumentCaptor.forClass(Duration.class);
        verify(telemetria).statusAlterado(eq(1L), eq(StatusOrdemServico.RECEBIDA),
                eq(StatusOrdemServico.EM_DIAGNOSTICO), tempo.capture());
        assertThat(tempo.getValue()).isGreaterThanOrEqualTo(Duration.ofMinutes(119));
        verify(notificacao).notificarMudancaStatus(salva, StatusOrdemServico.RECEBIDA);
    }

    @Test
    @DisplayName("usa a última entrada do histórico para medir o tempo no status")
    void tempoPeloHistorico() {
        OsHistoricoStatus entrada = OsHistoricoStatus.builder().statusDestino(StatusOrdemServico.RECEBIDA)
                .dataMudanca(LocalDateTime.now().minusMinutes(5)).build();
        when(historico.buscarPorOrdensServicoOrdenado(anyList())).thenReturn(List.of(entrada));

        Duration tempo = service.tempoNoStatus(os, StatusOrdemServico.RECEBIDA);

        assertThat(tempo).isBetween(Duration.ofMinutes(4), Duration.ofMinutes(6));
    }

    @Test
    @DisplayName("sem data de criação nem histórico, tempo é nulo")
    void tempoNulo() {
        os.setDataCriacao(null);
        when(historico.buscarPorOrdensServicoOrdenado(anyList())).thenReturn(List.of());
        assertThat(service.tempoNoStatus(os, StatusOrdemServico.RECEBIDA)).isNull();
    }

    @Test
    @DisplayName("sem mudança de status só salva")
    void semMudanca() {
        when(historico.buscarPorOrdensServicoOrdenado(anyList())).thenReturn(List.of());

        service.aplicar(os, o -> o.setObservacoes("x"), null);

        verify(repository).salvar(os);
        verify(historico, never()).salvar(any());
        verifyNoInteractions(notificacao);
    }

    @Test
    @DisplayName("falha no e-mail não derruba a transição")
    void falhaNaNotificacao() {
        when(historico.buscarPorOrdensServicoOrdenado(anyList())).thenReturn(List.of());
        RuntimeException erro = new RuntimeException("smtp fora");
        doThrow(erro).when(notificacao).notificarMudancaStatus(any(), any());

        OrdemServico salva = service.aplicar(os, OrdemServico::iniciarDiagnostico, null);

        assertThat(salva.getStatus()).isEqualTo(StatusOrdemServico.EM_DIAGNOSTICO);
        verify(telemetria).falhaIntegracao("email", "notificacao-status", erro);
    }
}
