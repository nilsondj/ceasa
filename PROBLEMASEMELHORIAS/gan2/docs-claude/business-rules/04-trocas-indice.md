# Fase 2 — Regras de Negócio: Módulo Trocas e Devoluções

> Quarto módulo da Fase 2, cobrindo o domínio já mapeado em dados na Fase 1
> ([data-model/03-trocas-devolucoes-garantias.md](../data-model/03-trocas-devolucoes-garantias.md)):
> núcleo do fluxo de ficha de troca, garantia de instalação, cortesia digital, e devolução a
> fornecedor.

## Documentos

| Sub-tema | Arquivo |
|---|---|
| Núcleo do Fluxo de Troca/Devolução/Cancelamento | [04a-nucleo-fluxo-trocas.md](04a-nucleo-fluxo-trocas.md) |
| Garantia de Instalação e Auditoria de Serviço | [04b-garantia-instalacao-auditoria.md](04b-garantia-instalacao-auditoria.md) |
| Corte de Serviço (Cortesia Digital) e Integração e-commerce | [04c-corte-servico-cortesia-digital.md](04c-corte-servico-cortesia-digital.md) |
| Devolução a Fornecedor e Integrações SAP/BI/WMS | [04d-devolucao-fornecedor-integracoes.md](04d-devolucao-fornecedor-integracoes.md) |

## Achados que exigem atenção antes de qualquer reimplementação

### ✅ Resolvida a incerteza que carregávamos desde a Fase 1
A regra "cortesia perdida após a 2ª troca" — que o próprio autor original do código havia
marcado com um comentário de dúvida (`// tem q ser 1 unica vez mesmo ??????`) — **nunca roda em
produção**. A função que a implementa (`TranSupDigCort`) é código morto, comprovado por grep
exaustivo: nenhuma chamada em todo o código-fonte. A regra que realmente vale (`TemSupDigCort`/
`ConsistirServico`, chamada a partir de `trocas.prg:18723`) é mais simples e não tem essa lógica
de contagem de trocas. **Não portar `TranSupDigCort` para o sistema novo** — seria reimplementar
uma regra que nem o próprio GAN aplica hoje. Ver [04c](04c-corte-servico-cortesia-digital.md).

### 🔴 Migração incompleta entre dois caminhos de código para a mesma coisa
O módulo de Garantia de Instalação está no meio de uma migração de agenda local (`FAGINST`/
`FAGLOG`) para um microsserviço externo. Uma rotina de cancelamento já teve o bloco antigo
comentado (nota do autor citando um chamado, `IN80352286`); a rotina equivalente para outro tipo
de cancelamento ainda usa o caminho antigo, ativo. Ou seja, **hoje convivem dois comportamentos
diferentes** dependendo de qual tela/fluxo o usuário usa para cancelar. Antes de reescrever,
confirmar com o time de negócio qual dos dois caminhos é o real "estado atual" a preservar — não
dá para simplesmente escolher um dos dois sem checar produção. Ver
[04b](04b-garantia-instalacao-auditoria.md).

### 🟡 Correção de nomenclatura: "corte" não existe, é "cortesia"
`ESERVCORT`/`SUPDIGCORT` não têm nada a ver com "corte" (suspensão) de serviço — é um sistema de
campanhas de **serviço gratuito** ("cortesia", suporte digital "GY") custeado por fabricantes.
Ajustar a nomenclatura do módulo/pacote no sistema novo para refletir isso corretamente. Ver
[04c](04c-corte-servico-cortesia-digital.md).

### 🟡 Regras de alçada de troca não são por valor
Diferente do que seria intuitivo (limite de valor exigindo aprovação de gerente), a alçada real
em `trocas.prg` é definida por **grupo/cargo do usuário** (`GANSENHA->SGRP`) e uma janela de 30
dias — com uma exceção hardcoded para financiamento BNDES (`SCPGTO="DS"`, tabela 66). Ver
[04a](04a-nucleo-fluxo-trocas.md).

### 🟡 `cancela_orm.prg` cria ficha "órfã" automaticamente (mudança recente)
Quando a ficha original não é encontrada, o cancelamento de ORM passou a criar uma ficha "órfã"
automaticamente em vez de simplesmente falhar — mudança datada de 24/09/2025. Confirmar se esse
é o comportamento desejado para o sistema novo ou um paliativo que não deveria ser herdado. Ver
[04a](04a-nucleo-fluxo-trocas.md).

### 🟡 O fluxo real de devolução a fornecedor não estava onde o nome sugeria
Os arquivos com nomes mais óbvios para essa regra (`sapgercont.prg`, `lib_bi.prg`,
`libregime.prg`, `lib_wms.prg`) praticamente não têm relação com `FDEVFOR` — zero ocorrências
num grep exaustivo. O fluxo real está espalhado em `gan_1.prg`/`gan_2.prg`/`ganlib1.prg`. Dois
modos de devolução a fornecedor coexistem: emissão direta (grava direto em `FDEVFOR`) e um
"Pedido de Devolução de Compra" (`PDEVCOMP`/`PDEVFOR`) que passa por confirmação antes de virar
NF. Também documentado que devolução a fornecedor **não** aparece no BI (`bi_trocas()` só exporta
o lado do cliente) — provável lacuna de visibilidade gerencial a considerar no sistema novo. Ver
[04d](04d-devolucao-fornecedor-integracoes.md).

### 🟢 Confirmações úteis
- A geração de ORM (ordem de coleta) depende de uma NF "R4" real existir antes — sem ela, o
  processo simplesmente não avança (sem erro explícito visível ao usuário nesse ponto).
- O campo `FTROCAS.RAV_*`/`RD_RUA` (marcado `[INFERÊNCIA]` na Fase 1) teve seu significado
  confirmado via um trecho de código morto desde 2020 que os escrevia a partir da conferência WMS.

## O que isso significa para uma reescrita em Java

1. **Não portar `TranSupDigCort`** nem a regra de "cortesia perdida na 2ª troca" — implementar
   apenas a regra que de fato roda hoje (`TemSupDigCort`).
2. Antes de portar o cancelamento de Garantia de Instalação, decidir explicitamente **qual dos
   dois caminhos de migração** (legado vs. microsserviço) é a base — não replicar os dois.
3. Modelar alçada de aprovação de troca por **papel/grupo do usuário**, não por faixa de valor,
   mantendo a exceção de financiamento como configuração explícita, não hardcoded.
4. Decidir conscientemente se a criação automática de ficha "órfã" no cancelamento de ORM deve
   ser preservada ou se era um paliativo a corrigir.
5. Dar visibilidade de BI à devolução a fornecedor no sistema novo, já que faltava no legado.

## Metodologia (igual à dos módulos anteriores)
Leitura integral dos arquivos pequenos/médios (com `trocas.prg`, de ~21.800 linhas, tratado como
caso especial: função central lida por completo, demais funções priorizadas por relevância via
grep de declarações). Para as bibliotecas gigantes `ganlib1-6.prg`/`lib_bi.prg`, grep de
declarações de função por palavras-chave do sub-tema seguido de leitura apenas do corpo das
funções candidatas. Toda regra cita a fonte; toda dedução sem confirmação explícita está marcada
**[INFERÊNCIA]**. Cada documento termina com uma lista de pontos que precisam de validação
humana antes de qualquer reescrita.
