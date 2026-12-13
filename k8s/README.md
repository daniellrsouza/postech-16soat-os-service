# Kubernetes — manifests do os-service

Manifests organizados com [Kustomize](https://kustomize.io/): uma `base` comum e um overlay por
ambiente. São aplicados no **Amazon EKS** pelo pipeline
[`.github/workflows/pipeline.yml`](../.github/workflows/pipeline.yml).

O que é do **cluster** (namespaces, metrics-server, NLB, filas SQS, tópicos SNS,
integração New Relic) fica no repositório
[postech-16soat-infra-k8s](https://github.com/daniellrsouza/postech-16soat-infra-k8s). O banco é o **RDS** do [postech-16soat-infra-db](https://github.com/daniellrsouza/postech-16soat-infra-db), com database e usuário próprios do serviço.

## Estrutura

```
k8s/
  base/
    deployment.yaml     Deployment os-service (probes, recursos, envFrom)
    service.yaml        Service NodePort (porta do ambiente vem do overlay)
    pdb.yaml            PodDisruptionBudget
    configmap.yaml      Configuração não sensível
  overlays/
    homolog/            namespace homolog · 1 réplica · NodePort 30081
    prod/               namespace prod · HPA 2–4 réplicas · NodePort 30080
      hpa.yaml
```

| Recurso | homolog | prod |
|---|---|---|
| Namespace | `homolog` | `prod` |
| Réplicas | 1 (orçamento do lab) | HPA 2–4 por CPU (alvo 70%) |
| Service NodePort | 30081 | 30080 |
| PDB `minAvailable` | 0 | 1 |
| Filas, tópicos e tabelas | prefixo `homolog-` | prefixo `prod-` |

### NodePorts dos 3 serviços

| Serviço | prod | homolog |
|---|---|---|
| os-service | 30080 | 30081 |
| billing-service | 30082 | 30083 |
| execution-service | 30084 | 30085 |

Cada porta é o contrato com um listener do NLB interno do `infra-k8s`. Não há ingress controller.

## Credenciais AWS

Os pods não recebem chave de acesso: o SDK usa a `LabRole` do nó pelo IMDS (o launch template do
`infra-k8s` usa hop limit 2). No AWS Academy não dá para criar role por serviço (IRSA).

## Secret `os-service-secrets`

Não é versionado: o pipeline o cria em cada deploy.

| Chave | Origem |
|---|---|
| `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD` | SSM (`/tech-challenge/shared/db-host`, `/tech-challenge/<env>/db-name`, `db-app-user`, `db-app-password`, os mesmos da Fase 3) |
| `JWT_SECRET` | SSM (`/tech-challenge/<env>/jwt-secret`), o mesmo usado pela Lambda e pelos outros serviços |
| `NEW_RELIC_LICENSE_KEY`, `MAIL_USERNAME`, `MAIL_PASSWORD` | GitHub Secrets |

## Validar localmente

```bash
kubectl kustomize k8s/overlays/homolog
kubectl kustomize k8s/overlays/prod
```
