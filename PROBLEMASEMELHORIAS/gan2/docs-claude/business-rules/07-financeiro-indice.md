# Fase 2 — Regras de Negócio: Módulo Financeiro

> Sétimo módulo da Fase 2, cobrindo os domínios já mapeados em dados na Fase 1
> ([data-model/07-financeiro-receber-carne.md](../data-model/07-financeiro-receber-carne.md) e
> [data-model/08-financeiro-boletos-pagar-ocorrencias.md](../data-model/08-financeiro-boletos-pagar-ocorrencias.md)):
> contas a receber/liberação de crédito, boletos bancários, pedido de compra/nota de débito, e
> liberação de NF de entrada/ocorrências/expiração de pedido.

## Documentos

| Sub-tema | Arquivo |
|---|---|
| Contas a Receber e Liberação de Crédito | [07a-contas-receber-liberacao-credito.md](07a-contas-receber-liberacao-credito.md) |
| Boletos Bancários | [07b-boletos-bancarios.md](07b-boletos-bancarios.md) |
| Pedido de Compra e Nota de Débito | [07c-pedido-compra-nota-debito.md](07c-pedido-compra-nota-debito.md) |
| Liberação de NF, Ocorrências e Expiração de Pedido | [07d-liberacao-ocorrencias-expiracao.md](07d-liberacao-ocorrencias-expiracao.md) |

## Achados que exigem atenção antes de qualquer reimplementação

### 🔴 Relatório de aging financeiro está gerando arquivo vazio
`sustain_agingfinc_financ.prg` — cujo nome e propósito original é gerar o CSV de aging financeiro
— hoje só executa a baixa automática por cartão/eletrônico; o trecho que gravava o CSV de aging
está com o código comentado/desativado. Se algum processo downstream ainda espera esse arquivo,
está recebendo dados vazios silenciosamente. Ver [07a](07a-contas-receber-liberacao-credito.md).

### 🔴 Transferência de titularidade de crédito sem alçada formal
`movcredito.prg` transfere crédito entre clientes **sem** o padrão de dupla autenticação/alçada
usado em `libera_credito.prg` — divergência de controle interno que vale levar ao time de
auditoria/segurança antes de decidir se replica esse atalho na reescrita. Ver
[07a](07a-contas-receber-liberacao-credito.md).

### 🔴 Pedido de compra gerado e aprovado automaticamente, sem revisão humana
`edifat.prg` (apesar do nome sugerir troca EDI em tempo real) é na verdade um gerador batch
diário de pedido de compra por reposição de estoque, com aprovação automática
(`OCAPROV1:="EDI"`, `OCUSER:="SISTEMA"`). Mesmo padrão de risco já visto no módulo Catálogo
(preço aprovado automaticamente) — vale uma revisão conjunta de todos os pontos do sistema onde
aprovação humana foi removida do fluxo. Ver [07c](07c-pedido-compra-nota-debito.md).

### 🟡 Status de boleto ambíguo: mesmo valor significa sucesso E erro terminal
`RETBOLBRAD.STATUS='C'` é usado tanto para "concluído com sucesso" quanto para "erro terminal,
não reprocessar" — indistinguíveis sem olhar outro campo. Candidato a redesenho explícito
(`SUCESSO`/`ERRO_TERMINAL` como valores separados) na reescrita. Ver [07b](07b-boletos-bancarios.md).

### 🟡 Dois modelos de boleto completamente diferentes coexistem
"Sem registro" (arquivo de retorno do banco, matching heurístico com o pedido) e "com registro"/
Cobrança Escritural (registrado via MQ/ESB antes da emissão, liquidado por um arquivo gerado pelo
**SAP**, não pelo banco) — mais complexo do que a Fase 1 documentou. Inclui uma tabela não
documentada na Fase 1 (`BOL_REGISTRO`), reconstruída a partir do uso no código. Ver
[07b](07b-boletos-bancarios.md).

### 🟡 Correção a um dado da própria Fase 1
`FP_OCORR.PAJUD1`/`PAJUD2` **não são campos de ajuizamento/jurídico** como inferido na Fase 1 —
são nomes de ajudantes de entrega (`FROMNOM->NAJUDANTE1/2`). Vale corrigir o data-model quando
houver oportunidade. Ver [07d](07d-liberacao-ocorrencias-expiracao.md).

### 🟢 Confirmações úteis
- **Reconhecimento de receita (IFRS15) e cashback só disparam na confirmação de entrega**, não no
  momento da venda — achado importante para modelar corretamente o motor financeiro/contábil da
  reescrita. Ver [07d](07d-liberacao-ocorrencias-expiracao.md).
- `FLIBCRED` tem **dois caminhos de escrita independentes**: liberação manual por alçada
  (`libera_credito.prg`, também usada pelo app do vendedor) e liberação automática restrita a
  casos de refaturamento no fechamento de caixa (`caixa_lib.prg`) — não são a mesma coisa.
- `ENTLIB` (liberação de NF de entrada) tem três rotas distintas: EDI/XML automático em lote,
  manual, e cross-docking — cada uma com seu próprio conjunto de validações.

## O que isso significa para uma reescrita em Java

1. Investigar se algum processo downstream depende do CSV de aging financeiro antes de assumir
   que a baixa automática por cartão é a única função ativa de `sustain_agingfinc_financ.prg`.
2. Decidir conscientemente se `movcredito.prg` deve ganhar o mesmo controle de alçada de
   `libera_credito.prg` na reescrita, ou se a ausência de alçada ali é intencional.
3. Fazer uma varredura dedicada por todos os pontos do sistema com "aprovação automática sem
   revisão humana" (já van dois casos: preço em `revetb.prg`, pedido de compra em `edifat.prg`)
   antes de decidir o modelo de governança do sistema novo.
4. Modelar status de boleto como enum com valores distintos para sucesso e erro terminal.
5. Confirmar a estrutura completa de `BOL_REGISTRO` com o DBA antes de migrar dados reais de
   Cobrança Escritural.

## Metodologia (igual à dos módulos anteriores)
Leitura integral dos arquivos pequenos/médios; para as bibliotecas gigantes `ganlib1-6.prg`, grep
de declarações de função por palavras-chave do sub-tema seguido de leitura apenas do corpo das
funções candidatas. Toda regra cita a fonte; toda dedução sem confirmação explícita está marcada
**[INFERÊNCIA]**. Cada documento termina com uma lista de pontos que precisam de validação
humana antes de qualquer reescrita.
