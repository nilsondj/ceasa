# Fase 2 — Regras de Negócio: Módulo Catálogo de Produtos

> Sexto módulo da Fase 2, cobrindo o domínio já mapeado em dados na Fase 1
> ([data-model/05-catalogo-produtos-cadastros-tecnicos.md](../data-model/05-catalogo-produtos-cadastros-tecnicos.md)):
> cadastro central de produto (MAT/ECADMAT), produto-serviço vinculado e regra fiscal de ICMS por
> produto, custo de reposição e preço, e conferência de recebimento/cidade de entrega/pedido
> digital "Terra".

## Documentos

| Sub-tema | Arquivo |
|---|---|
| Cadastro Central de Produto (MAT) | [06a-cadastro-produto-mat.md](06a-cadastro-produto-mat.md) |
| Produto-Serviço Vinculado, Linha e Fiscal por Produto | [06b-produto-servico-linha-fiscal.md](06b-produto-servico-linha-fiscal.md) |
| Custo de Reposição e Preço | [06c-custo-reposicao-preco.md](06c-custo-reposicao-preco.md) |
| Conferência de Recebimento, Cidade e Pedido Digital "Terra" | [06d-conferencia-cidade-pedido-digital.md](06d-conferencia-cidade-pedido-digital.md) |

## Achados que exigem atenção antes de qualquer reimplementação

### 🔴 Verificação fiscal de elegibilidade substituída por `.T.` incondicional
Em `RetCustoReposicao()` (`ganlib5.prg:17657`), a checagem de elegibilidade de UF/CD para o
regime tributário do CDPB foi comentada e substituída por um valor sempre verdadeiro — o
comentário original ainda está no código, mas o comportamento ativo ignora a condição. Como isso
afeta diretamente qual custo (bônus vs. normal) é usado, é um ponto crítico para validar com o
time fiscal/financeiro antes de portar a lógica de custo. Ver [06c](06c-custo-reposicao-preco.md).

### 🔴 Aprovação de preço totalmente automática, sem alçada humana encontrada
`revetb.prg` recalcula o preço de venda (markup, ICMS, PIS/COFINS, comissão, piso de preço) e
**aprova automaticamente** (`baprov`) — nenhum gate de aprovação humana foi localizado nesse
fluxo. Confirmar se isso é intencional (aprovação só acontece em outra tela não lida) antes de
assumir que a reescrita pode manter esse comportamento. Ver [06c](06c-custo-reposicao-preco.md).

### 🔴 Sem critério de desempate para regras fiscais de ICMS conflitantes
Quando duas linhas de `FICM_DTGRP` estão vigentes simultaneamente para o mesmo grupo+UF, não há
regra determinística de prioridade — a última processada vence silenciosamente, tanto no caminho
DBF quanto no Oracle. Ver [06b](06b-produto-servico-linha-fiscal.md).

### 🟡 MDM é o sistema de registro real do produto, não as telas do GAN
Desde ~2013-2014, quem grava oficialmente os dados de produto (status ativo/fora de linha/
substituído) é um sistema externo de MDM (Master Data Management), via
`mdm_integra_cadprod()`/`MDM_gravar_dados_CadProd()` em `libintegra.prg` — as próprias telas do
GAN ficam bloqueadas para edição manual quando o MDM está ativo (`_MDMATIVO`). Uma reescrita
precisa decidir se replica essa dependência externa ou internaliza o cadastro mestre de produto.
Ver [06a](06a-cadastro-produto-mat.md).

### 🟡 Bug de checksum de EAN confirmado pelo próprio código-fonte
Existe uma função `digean()` que um comentário adjacente chama explicitamente de errada, com uma
substituta `digean2()` ao lado — mas o gerador interno de EAN (`gera_ean()`) ainda usa a função
com bug. Não portar `digean()` para a reescrita. Ver [06a](06a-cadastro-produto-mat.md).

### 🟡 Heurística de auto-aprovação fiscal por correspondência de texto livre
`regrastrib.prg` aprova automaticamente regras de ICMS vindas da Systax com base em substring
matching num campo de apelido livre, sem revisão humana da alíquota/MVA real — risco de
compliance se uma regra for aprovada por engano. Ver [06b](06b-produto-servico-linha-fiscal.md).

### 🟡 `rcusto.prg`/`rpreco.prg` são motores quase duplicados
Fórmulas de cálculo e funções auxiliares idênticas entre os dois arquivos (confirmado por diff) —
candidatos a unificação na reescrita. Relacionado: `rpreco_simpl.prg` se recusa a rodar em
produção (trava explícita), mas `rcusto_simpl.prg` não tem a mesma trava — possível lacuna de
segurança operacional. Ver [06c](06c-custo-reposicao-preco.md).

### 🟢 Confirmações e correções úteis
- `EPREEAN.PEANFH`/`PEANCLT` recebem o **mesmo valor** na gravação via MDM — corrige a hipótese
  da Fase 1 de que poderiam divergir.
- `verif_assurant_dia.prg` processa **duas seguradoras** (Assurant e Zurich) no mesmo laço, e tem
  uma "Etapa 3 — Transferências" que é um bloco de código vazio, nunca implementado.
- `FROMNOM` (fluxo Ultrafast) é gravada diretamente via `PegaID`, sem relação confirmada com
  `FROMPRE` nos arquivos lidos — hipótese de vínculo direto da Fase 1 não se confirmou neste
  escopo.
- `DETENT`/`DETENTLIB` — nenhum arquivo investigado neste módulo toca essas tabelas; a hipótese
  da Fase 1 (conferência bruto→liberado) permanece não confirmada, lacuna explícita para
  investigação futura.
- Dois arquivos do escopo (`revetbe.prg`, `in86_gerabase.prg`) estão **totalmente desativados**
  (substituídos por alerta "ROTINA DESATIVADA" + milhares de linhas de código morto comentado).

## O que isso significa para uma reescrita em Java

1. Resolver com o time fiscal a checagem de elegibilidade comentada em `RetCustoReposicao()`
   antes de portar a lógica de custo por CD.
2. Confirmar onde (se em algum lugar) existe aprovação humana de preço antes de assumir que
   `revetb.prg` deve ser portado como totalmente automático.
3. Definir um critério de desempate explícito para regras fiscais de ICMS conflitantes — não
   herdar o comportamento "a última processada vence" silenciosamente.
4. Decidir conscientemente sobre a dependência do MDM externo para dados mestres de produto.
5. Investigar `DETENT`/`DETENTLIB` num levantamento dedicado antes de assumir a hipótese da
   Fase 1 como verdadeira.

## Metodologia (igual à dos módulos anteriores)
Leitura integral dos arquivos pequenos/médios; para as bibliotecas gigantes `ganlib1-6.prg` e
`libintegra.prg`/`libintegrator.prg`, grep de declarações de função/palavras-chave do sub-tema
seguido de leitura apenas do corpo das funções candidatas. Toda regra cita a fonte; toda dedução
sem confirmação explícita está marcada **[INFERÊNCIA]**. Cada documento termina com uma lista de
pontos que precisam de validação humana antes de qualquer reescrita.
