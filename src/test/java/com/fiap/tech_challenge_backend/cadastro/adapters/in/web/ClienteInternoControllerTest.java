package com.fiap.tech_challenge_backend.cadastro.adapters.in.web;

import com.fiap.tech_challenge_backend.cadastro.application.dto.BuscarClienteResponse;
import com.fiap.tech_challenge_backend.cadastro.application.exceptions.ClienteNaoEncontradoException;
import com.fiap.tech_challenge_backend.cadastro.application.ports.in.BuscarClienteUseCase;
import com.fiap.tech_challenge_backend.shared.infrastructure.security.SecurityConfig;
import com.fiap.tech_challenge_backend.shared.infrastructure.web.GlobalExceptionHandler;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Usa o SecurityConfig real: o endpoint só pode responder para a role SISTEMA. */
@WebMvcTest(ClienteInternoController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
@TestPropertySource(properties = {
        "app.security.enabled=true",
        "app.jwt.secret=segredo-de-teste-com-pelo-menos-32-caracteres"
})
@DisplayName("ClienteInternoController (D7)")
class ClienteInternoControllerTest {

    private static final String CPF = "52998224725";
    private static final String URL = "/internal/clientes/" + CPF;

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private BuscarClienteUseCase buscarClienteUseCase;

    private static SimpleGrantedAuthority role(String nome) {
        return new SimpleGrantedAuthority("ROLE_" + nome);
    }

    @Test
    @DisplayName("SISTEMA recebe só id e status do cliente")
    void sistemaRecebeIdEStatus() throws Exception {
        UUID id = UUID.randomUUID();
        when(buscarClienteUseCase.execute(CPF)).thenReturn(new BuscarClienteResponse(
                id, "Ana", CPF, "11999999999", "01001000", "10", "Rua A", null, "São Paulo", "SP", "ATIVO"));

        mockMvc.perform(get(URL).with(jwt().authorities(role("SISTEMA"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.status").value("ATIVO"))
                .andExpect(jsonPath("$.nome").doesNotExist());
    }

    @Test
    @DisplayName("cliente inexistente responde 404")
    void clienteInexistente() throws Exception {
        when(buscarClienteUseCase.execute(CPF)).thenThrow(new ClienteNaoEncontradoException(CPF));

        mockMvc.perform(get(URL).with(jwt().authorities(role("SISTEMA"))))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("token de cliente ou funcionário é recusado")
    void outrasRolesRecusadas() throws Exception {
        for (String r : new String[] {"CLIENTE", "FUNCIONARIO", "ADMIN"}) {
            mockMvc.perform(get(URL).with(jwt().authorities(role(r))))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    @DisplayName("sem token responde 401")
    void semToken() throws Exception {
        mockMvc.perform(get(URL)).andExpect(status().isUnauthorized());
    }
}
