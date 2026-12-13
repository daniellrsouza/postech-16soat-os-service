package com.fiap.tech_challenge_backend.atendimento.application.services;

import com.fiap.tech_challenge_backend.acesso.domain.entities.Usuario;
import com.fiap.tech_challenge_backend.atendimento.application.ports.out.EmailSenderPort;
import com.fiap.tech_challenge_backend.atendimento.domain.entities.OrdemServico;
import com.fiap.tech_challenge_backend.atendimento.domain.enums.StatusOrdemServico;
import com.fiap.tech_challenge_backend.cadastro.domain.entities.Cliente;
import com.fiap.tech_challenge_backend.cadastro.domain.entities.Veiculo;
import com.fiap.tech_challenge_backend.shared.domain.valueobjects.Email;
import com.fiap.tech_challenge_backend.shared.domain.valueobjects.Placa;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("OrdemServicoNotificacaoService")
class OrdemServicoNotificacaoServiceTest {

    @Mock
    private EmailSenderPort emailSenderPort;

    @Mock
    private OrdemServicoEnriquecimentoService enriquecimentoService;

    @InjectMocks
    private OrdemServicoNotificacaoService service;

    private Cliente clienteComEmail;
    private Cliente clienteSemUsuario;
    private Veiculo veiculo;

    @BeforeEach
    void setUp() {
        UUID usuarioId = UUID.randomUUID();
        Usuario usuario = Usuario.builder()
                .id(usuarioId)
                .nome("Cliente Teste")
                .email(new Email("cliente@email.com"))
                .build();

        clienteComEmail = new Cliente();
        clienteComEmail.setId(UUID.randomUUID());
        clienteComEmail.setNome("Cliente Teste");
        clienteComEmail.setUsuarioId(usuarioId);
        lenient().when(enriquecimentoService.resolverCliente(clienteComEmail.getId())).thenReturn(clienteComEmail);
        lenient().when(enriquecimentoService.resolverUsuarioDoCliente(clienteComEmail)).thenReturn(Optional.of(usuario));
        lenient().when(enriquecimentoService.resolverEmailCliente(clienteComEmail)).thenReturn("cliente@email.com");

        clienteSemUsuario = new Cliente();
        clienteSemUsuario.setId(UUID.randomUUID());
        clienteSemUsuario.setNome("Sem Usuario");
        lenient().when(enriquecimentoService.resolverCliente(clienteSemUsuario.getId())).thenReturn(clienteSemUsuario);
        lenient().when(enriquecimentoService.resolverUsuarioDoCliente(clienteSemUsuario)).thenReturn(Optional.empty());
        lenient().when(enriquecimentoService.resolverEmailCliente(clienteSemUsuario)).thenReturn(null);

        veiculo = new Veiculo();
        veiculo.setId(UUID.randomUUID());
        veiculo.setModelo("Gol");
        veiculo.setPlaca(new Placa("ABC1234"));
        lenient().when(enriquecimentoService.resolverVeiculo(veiculo.getId())).thenReturn(veiculo);

    }

    @Nested
    @DisplayName("notificarMudancaStatus")
    class NotificarMudancaStatus {

        @Test
        @DisplayName("deve enviar e-mail quando o cliente possui usuário e e-mail cadastrados")
        void deveEnviarEmailQuandoClienteTemEmail() {
            OrdemServico os = OrdemServico.builder()
                    .id(1L).clienteId(clienteComEmail.getId()).veiculoId(veiculo.getId())
                    .status(StatusOrdemServico.EM_EXECUCAO).build();

            service.notificarMudancaStatus(os, StatusOrdemServico.RECEBIDA);

            verify(emailSenderPort, times(1))
                    .enviarEmail(eq("cliente@email.com"), anyString(), anyString());
        }

        @Test
        @DisplayName("não deve enviar e-mail quando o cliente não possui usuário cadastrado")
        void naoDeveEnviarQuandoSemUsuario() {
            OrdemServico os = OrdemServico.builder()
                    .id(1L).clienteId(clienteSemUsuario.getId()).veiculoId(veiculo.getId())
                    .status(StatusOrdemServico.EM_EXECUCAO).build();

            service.notificarMudancaStatus(os, StatusOrdemServico.RECEBIDA);

            verify(emailSenderPort, never()).enviarEmail(anyString(), anyString(), anyString());
        }

        @Test
        @DisplayName("não deve enviar e-mail quando a ordem de serviço não possui cliente")
        void naoDeveEnviarQuandoSemCliente() {
            OrdemServico os = OrdemServico.builder()
                    .id(1L).veiculoId(veiculo.getId()).status(StatusOrdemServico.EM_EXECUCAO).build();

            service.notificarMudancaStatus(os, StatusOrdemServico.RECEBIDA);

            verify(emailSenderPort, never()).enviarEmail(anyString(), anyString(), anyString());
        }
        @ParameterizedTest
        @EnumSource(StatusOrdemServico.class)
        @DisplayName("deve montar o e-mail para qualquer status, inclusive os novos da saga")
        void deveEnviarParaTodosOsStatus(StatusOrdemServico status) {
            OrdemServico os = OrdemServico.builder()
                    .id(1L).clienteId(clienteComEmail.getId()).veiculoId(veiculo.getId())
                    .status(status).build();

            service.notificarMudancaStatus(os, null);

            verify(emailSenderPort).enviarEmail(eq("cliente@email.com"), eq("Atualização da OS #1: " + status.name()), anyString());
        }
    }
}
