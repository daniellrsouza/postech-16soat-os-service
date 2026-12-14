# ADR-017: Infra da Fase 3 reusada, um listener do NLB por serviço

- **Status:** Aceita (D6); roteamento proposto
- **Decisão do Daniel:** D6
- **Data:** 2026-12-13

## Contexto

A Fase 3 já tem rede, EKS, NLB interno, API Gateway por ambiente e pipelines. A entrada no cluster era um listener do NLB por ambiente apontando para o NodePort do monolito (ADR-005 da Fase 3).

## Decisão

Reusar infra-k8s, infra-db e lambda e criar três repositórios novos (D6). Cada serviço ganha um **NodePort fixo** e um **listener + target group** no NLB por ambiente (os 30080/30081, billing 30082/30083, execution 30084/30085), com uma integração do API Gateway por serviço. As rotas por prefixo ficam no repo lambda. Os recursos da Fase 3 viram os do os-service via `moved`, sem recriação.

## Consequências

Mantém o padrão da Fase 3 sem ingress controller (nenhum pod a mais nos nós). Cada serviço novo exige listener e rotas novos no Terraform.
