package com.fiap.tech_challenge_backend.cucumber.steps;

import com.fiap.tech_challenge_backend.acesso.adapters.out.persistence.UsuarioJpaRepository;
import com.fiap.tech_challenge_backend.acesso.adapters.out.persistence.UsuarioMapper;
import com.fiap.tech_challenge_backend.acesso.domain.entities.Usuario;
import com.fiap.tech_challenge_backend.acesso.domain.enums.PerfilUsuario;
import com.fiap.tech_challenge_backend.atendimento.adapters.out.messaging.PublicadorSagaEmMemoria;
import com.fiap.tech_challenge_backend.atendimento.application.dto.CriarOrdemServicoClienteRequestDTO;
import com.fiap.tech_challenge_backend.atendimento.application.dto.saga.MensagemSaga;
import com.fiap.tech_challenge_backend.atendimento.application.dto.saga.SagaResponseDTO;
import com.fiap.tech_challenge_backend.atendimento.application.ports.in.CriarOrdemServicoClienteUseCase;
import com.fiap.tech_challenge_backend.atendimento.application.ports.in.GerenciarSagaUseCase;
import com.fiap.tech_challenge_backend.atendimento.application.ports.in.ProcessarEventoSagaUseCase;
import com.fiap.tech_challenge_backend.atendimento.application.ports.out.OrdemServicoRepositoryPort;
import com.fiap.tech_challenge_backend.atendimento.domain.entities.OrdemServico;
import com.fiap.tech_challenge_backend.cadastro.adapters.out.persistence.ClienteJpaRepository;
import com.fiap.tech_challenge_backend.cadastro.adapters.out.persistence.ClienteMapper;
import com.fiap.tech_challenge_backend.cadastro.adapters.out.persistence.VeiculoJpaRepository;
import com.fiap.tech_challenge_backend.cadastro.adapters.out.persistence.VeiculoMapper;
import com.fiap.tech_challenge_backend.cadastro.domain.entities.Cliente;
import com.fiap.tech_challenge_backend.cadastro.domain.entities.Veiculo;
import com.fiap.tech_challenge_backend.shared.domain.valueobjects.Cep;
import com.fiap.tech_challenge_backend.shared.domain.valueobjects.CpfCnpj;
import com.fiap.tech_challenge_backend.shared.domain.valueobjects.Email;
import com.fiap.tech_challenge_backend.shared.domain.valueobjects.Placa;
import com.fiap.tech_challenge_backend.shared.domain.valueobjects.Telefone;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.pt.Dado;
import io.cucumber.java.pt.Então;
import io.cucumber.java.pt.Quando;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * BDD do fluxo completo da saga no os-service. Os participantes (execution e billing)
 * são simulados: os comandos ficam no {@link PublicadorSagaEmMemoria} e os eventos entram
 * pelo mesmo caso de uso que o listener SQS chama.
 */
public class SagaStepDefinitions {

    @Autowired private UsuarioJpaRepository usuarioJpaRepository;
    @Autowired private ClienteJpaRepository clienteJpaRepository;
    @Autowired private VeiculoJpaRepository veiculoJpaRepository;
    @Autowired private CriarOrdemServicoClienteUseCase criarOrdemServico;
    @Autowired private ProcessarEventoSagaUseCase processarEvento;
    @Autowired private GerenciarSagaUseCase gerenciarSaga;
    @Autowired private OrdemServicoRepositoryPort ordemServicoRepository;
    @Autowired private PublicadorSagaEmMemoria publicador;

    private String cpf;
    private String placa;
    private Long osId;
    private UUID sagaId;

    @Dado("um cliente cadastrado com CPF {string} e veículo de placa {string}")
    public void clienteComVeiculo(String cpf, String placa) {
        this.cpf = cpf;
        this.placa = placa;
        Usuario usuario = Usuario.builder()
                .nome("Cliente Saga")
                .email(new Email("cliente.saga@email.com"))
                .senha("$2a$10$92IXUNpkjO0rOQ5byMi.Ye4oKoEa3Ro9llC/.og/at2.uheWG/igi")
                .perfil(PerfilUsuario.CLIENTE)
                .cpfCnpj(new CpfCnpj(cpf))
                .build();
        Usuario salvo = UsuarioMapper.toDomain(usuarioJpaRepository.save(UsuarioMapper.toEntity(usuario)));
        Cliente cliente = Cliente.builder()
                .nome("Cliente Saga")
                .usuarioId(salvo.getId())
                .cpfCnpj(new CpfCnpj(cpf))
                .telefone(new Telefone("11987654321"))
                .cep(new Cep("01310100"))
                .rua("Av. Paulista")
                .numero("1000")
                .cidade("São Paulo")
                .estado("SP")
                .build();
        Cliente clienteSalvo = ClienteMapper.toDomain(clienteJpaRepository.save(ClienteMapper.toEntity(cliente)));
        Veiculo veiculo = Veiculo.builder()
                .placa(new Placa(placa))
                .marca("Fiat")
                .modelo("Argo")
                .ano(2022)
                .cor("Prata")
                .build();
        veiculoJpaRepository.save(VeiculoMapper.toEntity(veiculo));
    }

    @Dado("uma OS aberta para esse cliente com a queixa {string}")
    public void osAberta(String queixa) {
        publicador.limpar();
        osId = criarOrdemServico.criar(new CriarOrdemServicoClienteRequestDTO(cpf, placa, queixa, null, false)).id();
        sagaId = publicador.enviadosDaOs(osId).get(0).mensagem().sagaId();
    }

    @Dado("que o diagnóstico terminou e o orçamento de {string} foi gerado")
    public void orcamentoGerado(String valor) {
        receber("DiagnosticoIniciado", Map.of());
        receber("DiagnosticoConcluido", Map.of());
        receber("OrcamentoGerado", Map.of("tipo", "INICIAL", "orcamentoId", "1", "valorTotal", valor));
    }

    @Dado("que a OS já está em execução com pagamento de {string}")
    public void osEmExecucao(String valor) {
        orcamentoGerado(valor);
        receber("OrcamentoAprovado", Map.of("tipo", "INICIAL", "orcamentoId", "1"));
        receber("PagamentoConfirmado", Map.of("tipo", "INICIAL", "orcamentoId", "1", "valor", valor));
        receber("ReparoIniciado", Map.of());
        assertThat(os().getStatus().name()).isEqualTo("EM_EXECUCAO");
    }

    @Quando("chega o evento {string}")
    public void chegaEvento(String tipo) {
        receber(tipo, Map.of());
    }

    @Quando("chega o evento {string} com:")
    public void chegaEventoCom(String tipo, DataTable tabela) {
        receber(tipo, new HashMap<String, Object>(tabela.asMap(String.class, String.class)));
    }

    @Quando("chega o evento {string} com o id {string}")
    public void chegaEventoComId(String tipo, String messageId) {
        processarEvento.processar(new MensagemSaga(messageId, tipo, sagaId, osId, "corr-bdd", Instant.now(), Map.of()));
    }

    @Quando("o atendente cancela a OS com o motivo {string}")
    public void atendenteCancela(String motivo) {
        gerenciarSaga.cancelar(osId, motivo, null);
    }

    @Então("o comando {string} foi enviado ao {string}")
    public void comandoEnviado(String tipo, String destino) {
        List<String> enviados = publicador.enviadosDaOs(osId).stream()
                .map(c -> c.destino().name() + ":" + c.mensagem().tipo())
                .toList();
        assertThat(enviados).contains(destino + ":" + tipo);
    }

    @Então("a OS está com status {string}")
    public void statusDaOs(String status) {
        assertThat(os().getStatus().name()).isEqualTo(status);
    }

    @Então("o valor pago da OS é {string}")
    public void valorPago(String valor) {
        assertThat(os().getValorTotalAcumulado()).isEqualByComparingTo(new BigDecimal(valor));
    }

    @Então("a saga está na etapa {string} com status {string}")
    public void estadoDaSaga(String etapa, String status) {
        SagaResponseDTO saga = gerenciarSaga.consultar(osId);
        assertThat(saga.etapa().name()).isEqualTo(etapa);
        assertThat(saga.status().name()).isEqualTo(status);
    }

    @Então("o log da saga tem {int} passo {string} do tipo {string}")
    public void passosDaSaga(int quantidade, String direcao, String tipo) {
        long encontrados = gerenciarSaga.consultar(osId).passos().stream()
                .filter(p -> p.direcao().equals(direcao) && p.tipoMensagem().equals(tipo))
                .count();
        assertThat(encontrados).isEqualTo(quantidade);
    }

    private void receber(String tipo, Map<String, Object> dados) {
        processarEvento.processar(new MensagemSaga(UUID.randomUUID().toString(), tipo, sagaId, osId,
                "corr-bdd", Instant.now(), dados));
    }


    private OrdemServico os() {
        return ordemServicoRepository.buscarPorId(osId).orElseThrow();
    }
}
