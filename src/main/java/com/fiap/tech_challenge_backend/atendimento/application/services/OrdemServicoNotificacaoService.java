package com.fiap.tech_challenge_backend.atendimento.application.services;

import com.fiap.tech_challenge_backend.atendimento.application.ports.out.EmailSenderPort;
import com.fiap.tech_challenge_backend.atendimento.domain.entities.OrdemServico;
import com.fiap.tech_challenge_backend.atendimento.domain.enums.StatusOrdemServico;
import com.fiap.tech_challenge_backend.cadastro.domain.entities.Cliente;
import com.fiap.tech_challenge_backend.cadastro.domain.entities.Veiculo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;


/**
 * Concentra a construção de templates de e-mail e o envio de notificações relacionadas
 * a Ordens de Serviço. Extraído do antigo {@code OrdemServicoService} para que
 * cada caso de uso não precise reimplementar a mesma lógica de notificação.
 * Contexto Delimitado: atendimento
 * Camada: Application
 */
@Service
public class OrdemServicoNotificacaoService {

    private static final Logger log = LoggerFactory.getLogger(OrdemServicoNotificacaoService.class);

    private final EmailSenderPort emailSenderPort;
    private final OrdemServicoEnriquecimentoService enriquecimentoService;

    public OrdemServicoNotificacaoService(EmailSenderPort emailSenderPort,
                                           OrdemServicoEnriquecimentoService enriquecimentoService) {
        this.emailSenderPort = emailSenderPort;
        this.enriquecimentoService = enriquecimentoService;
    }

    public void notificarMudancaStatus(OrdemServico os, StatusOrdemServico statusAnterior) {
        if (os.getClienteId() == null) {
            return;
        }
        Cliente cliente = enriquecimentoService.resolverCliente(os.getClienteId());
        Veiculo veiculo = enriquecimentoService.resolverVeiculo(os.getVeiculoId());
        String emailCliente = obterEmailCliente(os, cliente);
        if (emailCliente == null) {
            return;
        }

        StatusOrdemServico statusAtual = os.getStatus();
        String assunto = String.format("Atualização da OS #%s: %s", os.getId(), statusAtual.name());
        String corpoHtml = montarTemplateEmailStatus(os, statusAnterior, cliente, veiculo);

        emailSenderPort.enviarEmail(emailCliente, assunto, corpoHtml);

        log.info("E-mail de status enviado | OS: {} | De: {} | Para: {}",
                os.getId(),
                statusAnterior != null ? statusAnterior.name() : "NENHUM",
                statusAtual.name());
    }

    private String obterEmailCliente(OrdemServico os, Cliente cliente) {
        String email = enriquecimentoService.resolverEmailCliente(cliente);
        if (email == null) {
            log.warn("OS {} sem email de cliente cadastrado. Notificação de status não enviada.", os.getId());
        }
        return email;
    }

    private String formatarStatus(StatusOrdemServico status) {
        if (status == null) {
            return "Criação da OS";
        }

        return switch (status) {
            case RECEBIDA -> "Recebida";
            case EM_DIAGNOSTICO -> "Diagnóstico";
            case AGUARDANDO_APROVACAO -> "Aguardando Aprovação";
            case AGUARDANDO_PAGAMENTO -> "Aguardando Pagamento";
            case EM_EXECUCAO -> "Em Execução";
            case FINALIZADA -> "Finalizada";
            case ENTREGUE -> "Entregue";
            case CANCELADA -> "Cancelada";
        };
    }

    private String mensagemStatus(StatusOrdemServico status) {
        return switch (status) {
            case RECEBIDA -> "Sua ordem foi recebida e entrou na fila de atendimento.";
            case EM_DIAGNOSTICO -> "Nossa equipe está realizando o diagnóstico do veículo.";
            case AGUARDANDO_APROVACAO -> "O orçamento foi concluído e aguarda sua aprovação.";
            case AGUARDANDO_PAGAMENTO -> "O orçamento foi aprovado e aguarda a confirmação do pagamento.";
            case EM_EXECUCAO -> "Os serviços foram aprovados e já estão em execução.";
            case FINALIZADA -> "Os serviços foram finalizados e o veículo está pronto para retirada.";
            case ENTREGUE -> "Seu veículo foi entregue com sucesso.";
            case CANCELADA -> "Sua ordem de serviço foi cancelada.";
        };
    }

    private String montarTemplateEmailStatus(OrdemServico os, StatusOrdemServico statusAnterior,
                                              Cliente cliente, Veiculo veiculo) {
        return "<!DOCTYPE html>" +
                "<html lang=\"pt-BR\">" +
                "<head>" +
                "  <meta charset=\"UTF-8\">" +
                "  <meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">" +
                "  <style>" +
                "    body { font-family: Arial, sans-serif; line-height: 1.6; color: #333; }" +
                "    .container { max-width: 600px; margin: 0 auto; padding: 20px; }" +
                "    .header { background-color: #2c3e50; color: white; padding: 20px; text-align: center; border-radius: 5px 5px 0 0; }" +
                "    .content { background-color: #ecf0f1; padding: 20px; border-radius: 0 0 5px 5px; }" +
                "    .box { background-color: #fff; padding: 15px; border-left: 4px solid #3498db; margin: 15px 0; }" +
                "    .footer { margin-top: 20px; font-size: 12px; color: #7f8c8d; text-align: center; }" +
                "  </style>" +
                "</head>" +
                "<body>" +
                "  <div class=\"container\">" +
                "    <div class=\"header\">" +
                "      <h1>Status da sua Ordem de Serviço</h1>" +
                "    </div>" +
                "    <div class=\"content\">" +
                "      <p>Olá, " + cliente.getNome() + ".</p>" +
                "      <p>Sua OS #" + os.getId() + " teve uma atualização de status.</p>" +
                "      <div class=\"box\">" +
                "        <p><strong>Status anterior:</strong> " + formatarStatus(statusAnterior) + "</p>" +
                "        <p><strong>Status atual:</strong> " + formatarStatus(os.getStatus()) + "</p>" +
                "        <p><strong>Veículo:</strong> " + veiculo.getModelo() + " - " + veiculo.getPlaca() + "</p>" +
                "      </div>" +
                "      <p>" + mensagemStatus(os.getStatus()) + "</p>" +
                "    </div>" +
                "    <div class=\"footer\">" +
                "      <p>Este é um e-mail automático. Não responda diretamente.</p>" +
                "    </div>" +
                "  </div>" +
                "</body>" +
                "</html>";
    }

}
