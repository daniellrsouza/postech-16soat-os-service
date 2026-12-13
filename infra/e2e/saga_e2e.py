#!/usr/bin/env python3
"""Roteiro ponta a ponta da saga (ambiente local do docker compose).

Percorre: OS aberta -> diagnóstico -> orçamento -> aprovação -> pagamento (simulado) -> reparo
-> orçamento adicional -> conclusão; e um segundo cenário com falha no reparo e estorno.
Gera os tokens com o JWT_SECRET local (o mesmo do docker compose). Só biblioteca padrão.

Uso: JWT_SECRET=... python3 saga_e2e.py
"""
import base64, hashlib, hmac, json, os, sys, time, urllib.request, urllib.error

OS_URL = os.getenv("OS_URL", "http://localhost:8080")
BILLING_URL = os.getenv("BILLING_URL", "http://localhost:8082")
EXECUTION_URL = os.getenv("EXECUTION_URL", "http://localhost:8083")
SEGREDO = os.getenv("JWT_SECRET", "uma-chave-local-de-desenvolvimento-com-32-caracteres")
CPF, PLACA, EMAIL_CLIENTE = "52998224725", "ABC1234", "ana.ribeiro@cliente.local"


def b64(dados: bytes) -> str:
    return base64.urlsafe_b64encode(dados).rstrip(b"=").decode()


def token(sub: str, role: str) -> str:
    agora = int(time.time())
    cab = b64(json.dumps({"alg": "HS256", "typ": "JWT"}).encode())
    corpo = b64(json.dumps({"sub": sub, "role": role, "iat": agora, "exp": agora + 3600}).encode())
    assinatura = hmac.new(SEGREDO.encode(), f"{cab}.{corpo}".encode(), hashlib.sha256).digest()
    return f"{cab}.{corpo}.{b64(assinatura)}"


ADMIN = token("admin@oficina.com", "ADMIN")
MECANICO = token("mecanico@oficina.com", "FUNCIONARIO")
CLIENTE = token(EMAIL_CLIENTE, "CLIENTE")


def chamar(metodo, url, tok, corpo=None):
    dados = json.dumps(corpo).encode() if corpo is not None else None
    req = urllib.request.Request(url, data=dados, method=metodo, headers={
        "Authorization": f"Bearer {tok}", "Content-Type": "application/json", "X-Correlation-Id": "e2e-saga"})
    try:
        with urllib.request.urlopen(req, timeout=15) as r:
            texto = r.read().decode()
            return json.loads(texto) if texto else None
    except urllib.error.HTTPError as e:
        sys.exit(f"ERRO {metodo} {url}: {e.code} {e.read().decode()}")


def esperar(descricao, funcao, tentativas=30):
    for _ in range(tentativas):
        valor = funcao()
        if valor:
            print(f"  ok: {descricao}")
            return valor
        time.sleep(1)
    sys.exit(f"FALHOU esperando: {descricao}")


def status_os(os_id):
    return chamar("GET", f"{OS_URL}/api/v1/ordens-servico/saga?id={os_id}", ADMIN)


def os_com_status(os_id, status):
    return lambda: chamar("GET", f"{OS_URL}/api/v1/ordens-servico/buscar?id={os_id}", ADMIN)["status"] == status


def orcamento_pendente(os_id, tipo):
    def buscar():
        lista = chamar("GET", f"{BILLING_URL}/api/v1/orcamentos?osId={os_id}", MECANICO)
        return next((o for o in lista if o["tipo"] == tipo and o["status"] == "PENDENTE"), None)
    return buscar


def execucao_com_status(os_id, status):
    def ver():
        try:
            return chamar("GET", f"{EXECUTION_URL}/api/v1/execucoes/{os_id}", MECANICO)["status"] == status
        except SystemExit:
            return False
    return ver


def pagar(orcamento_id, aprovado=True):
    chamar("POST", f"{BILLING_URL}/api/v1/orcamentos/{orcamento_id}/aprovar", CLIENTE)
    chamar("POST", f"{BILLING_URL}/api/v1/pagamentos/simulador?orcamentoId={orcamento_id}&aprovado={str(aprovado).lower()}", CLIENTE)


def abrir_os():
    os_criada = chamar("POST", f"{OS_URL}/api/v1/ordens-servico/criar", ADMIN,
                       {"cpfCnpjCliente": CPF, "placaVeiculo": PLACA, "queixaCliente": "Barulho ao frear", "urgente": False})
    print(f"OS {os_criada['id']} aberta")
    esperar("execution recebeu a OS", execucao_com_status(os_criada["id"], "AGUARDANDO_DIAGNOSTICO"))
    return os_criada["id"]


def diagnosticar(os_id, servico, peca, qtd):
    chamar("POST", f"{EXECUTION_URL}/api/v1/execucoes/{os_id}/diagnostico/iniciar", MECANICO)
    esperar("OS EM_DIAGNOSTICO", os_com_status(os_id, "EM_DIAGNOSTICO"))
    chamar("POST", f"{EXECUTION_URL}/api/v1/execucoes/{os_id}/diagnostico/concluir", MECANICO,
           {"itens": [{"tipo": "SERVICO", "itemId": servico, "quantidade": 1},
                      {"tipo": "PECA", "itemId": peca, "quantidade": qtd}]})
    return esperar("orçamento inicial gerado no billing", orcamento_pendente(os_id, "INICIAL"))


def main():
    servico = chamar("POST", f"{EXECUTION_URL}/api/v1/catalogo/servicos", ADMIN,
                     {"nome": "Troca de pastilhas", "precoMaoDeObra": 150.00})["id"]
    pastilha = chamar("POST", f"{EXECUTION_URL}/api/v1/catalogo/pecas", ADMIN,
                      {"nome": "Pastilha de freio", "precoVenda": 100.00, "quantidadeEstoque": 10, "quantidadeMinima": 2})["id"]
    disco = chamar("POST", f"{EXECUTION_URL}/api/v1/catalogo/pecas", ADMIN,
                   {"nome": "Disco de freio", "precoVenda": 220.00, "quantidadeEstoque": 4, "quantidadeMinima": 1})["id"]

    print("\n== Cenário 1: fluxo completo com orçamento adicional")
    os_id = abrir_os()
    orc = diagnosticar(os_id, servico, pastilha, 2)
    esperar("OS AGUARDANDO_APROVACAO", os_com_status(os_id, "AGUARDANDO_APROVACAO"))
    pagar(orc["id"])
    esperar("OS EM_EXECUCAO depois do pagamento", os_com_status(os_id, "EM_EXECUCAO"))
    esperar("execution na fila de reparo", execucao_com_status(os_id, "AGUARDANDO_REPARO"))
    chamar("POST", f"{EXECUTION_URL}/api/v1/execucoes/{os_id}/reparo/iniciar", MECANICO)
    chamar("POST", f"{EXECUTION_URL}/api/v1/execucoes/{os_id}/reparo/adicional", MECANICO,
           {"itens": [{"tipo": "PECA", "itemId": disco, "quantidade": 2}]})
    adicional = esperar("orçamento adicional gerado", orcamento_pendente(os_id, "ADICIONAL"))
    pagar(adicional["id"])
    esperar("execution voltou ao reparo com o adicional", execucao_com_status(os_id, "EM_REPARO"))
    chamar("POST", f"{EXECUTION_URL}/api/v1/execucoes/{os_id}/reparo/concluir", MECANICO)
    esperar("OS FINALIZADA", os_com_status(os_id, "FINALIZADA"))
    saga = status_os(os_id)
    print(f"  saga {saga['status']} em {saga['etapa']} com {len(saga['passos'])} passos")
    assert saga["status"] == "CONCLUIDA"

    print("\n== Cenário 2: falha no reparo -> compensação (estorno e devolução de peças)")
    os_id = abrir_os()
    orc = diagnosticar(os_id, servico, pastilha, 1)
    pagar(orc["id"])
    esperar("OS EM_EXECUCAO", os_com_status(os_id, "EM_EXECUCAO"))
    esperar("execution na fila de reparo", execucao_com_status(os_id, "AGUARDANDO_REPARO"))
    chamar("POST", f"{EXECUTION_URL}/api/v1/execucoes/{os_id}/reparo/iniciar", MECANICO)
    chamar("POST", f"{EXECUTION_URL}/api/v1/execucoes/{os_id}/reparo/falha", MECANICO, {"motivo": "Cilindro mestre danificado"})
    esperar("OS CANCELADA", os_com_status(os_id, "CANCELADA"))
    esperar("saga COMPENSADA (estorno confirmado)", lambda: status_os(os_id)["status"] == "COMPENSADA")
    esperar("execution CANCELADA", execucao_com_status(os_id, "CANCELADA"))
    orcs = chamar("GET", f"{BILLING_URL}/api/v1/orcamentos?osId={os_id}", MECANICO)
    print(f"  orçamentos: {[o['status'] for o in orcs]}")
    estoque = chamar("GET", f"{EXECUTION_URL}/api/v1/catalogo/pecas/{pastilha}", MECANICO)["quantidadeEstoque"]
    print(f"  estoque de pastilhas: {estoque} (10 - 2 do cenário 1)")
    assert estoque == 8
    print("\nSaga validada ponta a ponta.")


if __name__ == "__main__":
    main()
