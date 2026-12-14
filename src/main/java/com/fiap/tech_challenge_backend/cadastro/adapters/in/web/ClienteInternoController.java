package com.fiap.tech_challenge_backend.cadastro.adapters.in.web;

import com.fiap.tech_challenge_backend.cadastro.application.dto.BuscarClienteResponse;
import com.fiap.tech_challenge_backend.cadastro.application.ports.in.BuscarClienteUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Endpoint de serviço para a Lambda de autenticação por CPF (D7): a Lambda deixa
 * de ler o banco do os-service e consulta o cliente por aqui, pelo NLB interno.
 * Só aceita token com role SISTEMA, que a própria Lambda assina com o JWT_SECRET
 * do ambiente (validade curta). Devolve só o necessário para emitir o token.
 *
 * Contexto Delimitado: cadastro
 */
@RestController
@RequestMapping("/internal/clientes")
@SecurityRequirement(name = "bearerAuth")
public class ClienteInternoController {

    private final BuscarClienteUseCase buscarClienteUseCase;

    public ClienteInternoController(BuscarClienteUseCase buscarClienteUseCase) {
        this.buscarClienteUseCase = buscarClienteUseCase;
    }

    @GetMapping("/{cpfCnpj}")
    @PreAuthorize("hasRole('SISTEMA')")
    @Operation(summary = "Busca id e status do cliente por CPF/CNPJ (uso da Lambda de autenticação)")
    public ClienteAutenticavelResponse buscar(@PathVariable String cpfCnpj) {
        BuscarClienteResponse cliente = buscarClienteUseCase.execute(cpfCnpj);
        return new ClienteAutenticavelResponse(cliente.id(), cliente.status());
    }

    public record ClienteAutenticavelResponse(UUID id, String status) {
    }
}
