package com.fiap.tech_challenge_backend.atendimento.adapters.out;

import com.fiap.tech_challenge_backend.atendimento.application.dto.saga.PassoSagaDTO;
import com.fiap.tech_challenge_backend.atendimento.domain.saga.EtapaSaga;
import com.fiap.tech_challenge_backend.atendimento.domain.saga.SagaOrdemServico;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.sql.DriverManager;

import static org.assertj.core.api.Assertions.assertThat;

@ActiveProfiles("test-integration-auth")
@SpringBootTest
@Testcontainers(disabledWithoutDocker = true)
@DisplayName("SagaRepositoryAdapter - PostgreSQL real com a V22")
class SagaRepositoryAdapterIT {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void configurar(DynamicPropertyRegistry registry) throws Exception {
        try (var conexao = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
             var sql = conexao.createStatement()) {
            sql.execute("CREATE ROLE leitura_clientes NOLOGIN");
        }
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
    }

    @Autowired
    private SagaRepositoryAdapter sagaRepository;

    @Test
    @DisplayName("salva a saga, registra passos em ordem e garante idempotência por messageId")
    void persisteSaga() {
        SagaOrdemServico saga = SagaOrdemServico.iniciar(20260001L, "corr-it");
        sagaRepository.salvar(saga);
        saga.avancarPara(EtapaSaga.ORCAMENTO);
        sagaRepository.salvar(saga);

        assertThat(sagaRepository.buscarPorOrdemServicoId(20260001L)).get()
                .extracting(SagaOrdemServico::getEtapa).isEqualTo(EtapaSaga.ORCAMENTO);
        assertThat(sagaRepository.buscarPorId(saga.getId())).isPresent();

        sagaRepository.registrarPasso(saga.getId(), "IniciarDiagnostico", "ENVIADO", "EXECUTION");
        sagaRepository.registrarPasso(saga.getId(), "DiagnosticoConcluido", "RECEBIDO", null);
        assertThat(sagaRepository.listarPassos(saga.getId()))
                .extracting(PassoSagaDTO::tipoMensagem).containsExactly("IniciarDiagnostico", "DiagnosticoConcluido");

        assertThat(sagaRepository.registrarMensagemSeNova("msg-it-1")).isTrue();
        assertThat(sagaRepository.registrarMensagemSeNova("msg-it-1")).isFalse();
    }
}
