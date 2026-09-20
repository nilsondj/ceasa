# Fase 2 — Regras de Negócio: Módulo Cadastros

> Piloto da Fase 2 (regras de negócio). Cobre o mesmo domínio já mapeado em dados na Fase 1
> ([data-model/06-cadastros-cliente-fornecedor-geografia.md](../data-model/06-cadastros-cliente-fornecedor-geografia.md)):
> cliente, fornecedor, crédito, login/senha/segurança, endereço/CEP/DNE e integrações
> (SAP, RM, fiscal, e-commerce). Reconstruído lendo o corpo real das funções — não apenas
> uso de campos — em ~40 arquivos `.prg` e nas funções relevantes extraídas das bibliotecas
> compartilhadas `ganlib1-6.prg` (60-90 mil linhas cada, não lidas na íntegra).

## Documentos

| Sub-tema | Arquivo |
|---|---|
| Cliente, Fornecedor e Bloqueio de Crédito | [01a-cliente-fornecedor-credito.md](01a-cliente-fornecedor-credito.md) |
| Login, Senha e Segurança | [01b-login-senha-seguranca.md](01b-login-senha-seguranca.md) |
| Endereço, CEP e Base DNE (Correios) | [01c-endereco-cep-dne.md](01c-endereco-cep-dne.md) |
| Integrações de Cadastro (SAP, Fiscal, PDV) | [01d-integracoes-cadastro-sap-fiscal.md](01d-integracoes-cadastro-sap-fiscal.md) |

## Achados que exigem atenção antes de qualquer reimplementação

### 🔴 Vulnerabilidade de segurança real (não é só nota para a reescrita)
A senha do usuário GAN não usa hash — `LE_CRIPTO` (`ganlib1.prg`) é uma **cifra de César
reversível**, cuja chave deriva do primeiro caractere da própria senha. Prova direta no código:
`LE_CRIPTO("FAST") == "VQcd"`, valor que está **hardcoded** em `libsecurity.prg:347` como gatilho
de expiração forçada — porque `"FAST"` é a senha padrão atribuída a **todo usuário novo**
(`apilg.prg:776`). Qualquer um com acesso à tabela `GANSENHA` recupera a senha original.
Ver [01b](01b-login-senha-seguranca.md#criptografia--armazenamento-de-senha-le_cripto--achado-crítico-de-segurança).

### 🔴 Marcador de conflito de merge não resolvido em produção
`IsContribuinte` em `ganlib4.prg:72469-72473` contém um marcador de merge do controle de versão
(CVS) nunca resolvido — encontrado independentemente por dois agentes diferentes (análise de
cliente/fornecedor e análise de integrações SAP), o que reforça a confiança do achado. É preciso
verificar em produção qual dos dois ramos do conflito está realmente em execução.
Ver [01a](01a-cliente-fornecedor-credito.md) e [01d](01d-integracoes-cadastro-sap-fiscal.md).

### 🟡 `SCADGER.RSTATUS` tem dois vocabulários conflitantes
O fluxo de fornecedor (integração SAP) usa `L/I/N/V/B`; o bloqueio manual de cliente usa `'C'`.
Bloqueio manual seta `RBLOQ`/`RSTATUS='C'`, mas o desbloqueio manual **nunca reverte
`RSTATUS`** — assimetria que pode deixar clientes "presos" num estado inconsistente.
Quatro mecanismos independentes de bloqueio de crédito/venda coexistem (manual, automático por
recálculo de inadimplência, SPC/Serasa, e bloqueio de operação interestadual) sem uma única
fonte de verdade sobre "o cliente pode comprar?". Ver [01a](01a-cliente-fornecedor-credito.md).

### 🟡 Validação de CEP não é algorítmica
"CEP válido" = "existe na tabela `SCADDNE`", ponto. Uma extensão de 2026 (demanda `DMND0002095`)
passou a **criar cidade nova em `SCADCID` automaticamente** via API dos Correios quando o CEP
não é encontrado — contrariando o processo manual histórico, que sempre exigia cidade
pré-cadastrada. Há também uma lista hardcoded de ~60 pares (Cidade, UF) para compensar cidades
homônimas em UFs diferentes (ex.: "Queimados" existe em CE, PR e RJ). Ver [01c](01c-endereco-cep-dne.md).

### 🟡 Código morto e validações desativadas
- Validação de e-mail de fornecedor por Protocolo ICMS 42/2009 está desativada (`CheckEmailFornecedor`).
- `atualiza_gansenha.prg` e `ctrl_login1.prg` (login antigo) parecem desativados/obsoletos.
- Ramo `"N"` de `CargoAlcada` parece código morto; `IsAuthorized` parece placeholder nunca completado.

## O que isso significa para uma reescrita em Java

Nenhuma dessas regras deve ser portada "no automático":
1. A criptografia de senha **deve** ser trocada por hash real (BCrypt/Argon2) — não replicar `LE_CRIPTO`.
2. O merge conflict em `IsContribuinte` precisa ser resolvido com o time de negócio antes de virar código — os dois ramos podem ter semânticas diferentes.
3. `RSTATUS`/`RBLOQ` merecem um único modelo de estado consolidado no sistema novo, não a réplica dos dois vocabulários conflitantes.
4. A criação automática de cidade via Correios é uma mudança de comportamento relativamente recente — confirmar se é o comportamento desejado no sistema novo ou um efeito colateral não intencional.

## Metodologia (comum aos 4 documentos)
1. Leitura integral dos arquivos `.prg` pequenos/médios diretamente relacionados ao sub-tema.
2. Para as bibliotecas gigantes `ganlib1-6.prg`: `grep` de declarações `FUNCTION`/`STATIC FUNCTION`
   por palavras-chave do sub-tema, seguido de leitura apenas do corpo das funções candidatas.
3. Toda regra cita a fonte (`arquivo.prg:linha` ou nome da função); toda dedução sem confirmação
   explícita no código está marcada **[INFERÊNCIA]**.
4. Mensagens de erro/alerta foram citadas literalmente sempre que possível, por revelarem a regra
   de negócio exata na própria interface do sistema.
