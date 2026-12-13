package com.fiap.tech_challenge_backend.atendimento.adapters.in.web;

import com.fiap.tech_challenge_backend.atendimento.adapters.in.web.constants.AtendimentoApiPaths;
import com.fiap.tech_challenge_backend.atendimento.application.dto.OrdemServicoResponseDTO;
import com.fiap.tech_challenge_backend.atendimento.application.dto.saga.SagaResponseDTO;
import com.fiap.tech_challenge_backend.atendimento.application.ports.in.GerenciarSagaUseCase;
import com.fiap.tech_challenge_backend.atendimento.domain.enums.StatusOrdemServico;
import com.fiap.tech_challenge_backend.atendimento.domain.saga.EtapaSaga;
import com.fiap.tech_challenge_backend.atendimento.domain.saga.StatusSaga;
import com.fiap.tech_challenge_backend.config.TestSecurityConfig;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;

@WebMvcTest(SagaOrdemServicoController.class)
@Import(TestSecurityConfig.class)
@DisplayName("SagaOrdemServicoController")
class SagaOrdemServicoControllerTest {

    @Autowired private MockMvc mockMvc;
    @MockBean private GerenciarSagaUseCase gerenciarSaga;

    private static OrdemServicoResponseDTO osCancelada() {
        return new OrdemServicoResponseDTO(1L, null, null, null, null, StatusOrdemServico.CANCELADA,
                BigDecimal.ZERO, BigDecimal.ZERO, "q", null, LocalDateTime.now(), null, null, false, "motivo");
    }

    @Test
    @WithMockUser(roles = "FUNCIONARIO")
    @DisplayName("GET saga devolve etapa e status")
    void consultar() throws Exception {
        when(gerenciarSaga.consultar(1L)).thenReturn(new SagaResponseDTO(UUID.randomUUID(), 1L, EtapaSaga.REPARO,
                StatusSaga.ATIVA, "c", LocalDateTime.now(), LocalDateTime.now(), List.of()));

        mockMvc.perform(get(AtendimentoApiPaths.OS_BASE + AtendimentoApiPaths.SAGA).param("id", "1"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("REPARO")));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    @DisplayName("POST cancelar repassa o motivo")
    void cancelarComMotivo() throws Exception {
        when(gerenciarSaga.cancelar(eq(1L), eq("desistiu"), any())).thenReturn(osCancelada());

        mockMvc.perform(post(AtendimentoApiPaths.OS_BASE + AtendimentoApiPaths.CANCELAR_OS).param("id", "1")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"motivo\":\"desistiu\"}"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("CANCELADA")));
        verify(gerenciarSaga).cancelar(eq(1L), eq("desistiu"), any());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    @DisplayName("POST cancelar sem corpo usa motivo nulo")
    void cancelarSemCorpo() throws Exception {
        when(gerenciarSaga.cancelar(eq(1L), isNull(), any())).thenReturn(osCancelada());

        mockMvc.perform(post(AtendimentoApiPaths.OS_BASE + AtendimentoApiPaths.CANCELAR_OS).param("id", "1"))
                .andExpect(status().isOk());
        verify(gerenciarSaga).cancelar(eq(1L), isNull(), any());
    }

}
