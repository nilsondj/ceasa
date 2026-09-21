# Motor de Movimentação Física de Estoque (EMOVIMTO / ESTOQ)

> Engenharia reversa de regras de negócio (não modelo de dados) do motor que grava movimentações
> em `EMOVIMTO` e mantém o saldo em `ESTOQ`/`ESTOQLOC`. Complementa (sem duplicar)
> `docs-claude/data-model/04-estoque-movimentacao-wms.md` (estrutura de campos/índices de
> `ESTOQ`/`EMOVIMTO`/`ESTOQRES`) e `docs-claude/business-rules/02a-emissao-nfe-venda.md` (emissão
> fiscal e `Cancela_NF`). Aqui o foco é **o que dispara e como se calcula** cada gravação física.
>
> Arquivos lidos integralmente: `cor_est3.prg`, `cor_nf_emovimto.prg`, `cor_nfpend.prg`,
> `despack.prg`. Arquivos gigantes (`caixa_lib.prg`, `caixa_lib_old.prg`, `trocas.prg`, `gan_1.prg`,
> `gan_2.prg`, `gan_23f.prg`, `gan_467.prg`, `ganlib1-6.prg`) foram varridos por `grep` de
> `EMOVIMTO`/`ESTOQ->`/`ATUAL_STOCK(` e lidos em profundidade apenas nos trechos relevantes —
> citados com `arquivo:linha`.
>
> **Achado central**: praticamente toda gravação física de estoque do sistema (venda, devolução,
> transferência, ajuste de inventário, entrada de compra) passa por uma única função genérica,
> `ATUAL_STOCK()` (`ganlib1.prg:4083`), e sua irmã `ATUAL_PEND()` (`ganlib1.prg:3902`, grava em
> `EMOVPEND`, não em `EMOVIMTO`). `caixa_lib.prg` (o "caixa"/PDV) **não chama** `ATUAL_STOCK`
> nenhuma vez — ver seção dedicada abaixo.

---

## Núcleo do motor: `ATUAL_STOCK()` (`ganlib1.prg:4060-4546`)

### Assinatura e parâmetros (documentados no próprio cabeçalho do código, `ganlib1.prg:4060-4082`)

```
FUNCTION ATUAL_STOCK(PV1, PV2, PV3, PV4, pSerie, PV5, PV6, PV7, PV8, PV9, PV10, PV11,
                      PV12, PV13, PV14, pvk, pvz, pvdt, pCodFor, pcChaveOrigem)
```

| Parâmetro | Significado (comentário original) |
|---|---|
| PV1 | Código do produto (14 posições, `EFAB+ECOD`/`MCOD`) |
| PV2 | Tipo de Movimento (`MMOV`, FK para `ECADMOV.TCOD`) |
| PV3 | Código do Fornecedor / Cliente |
| PV4 | Número do Documento |
| pSerie | Série do Documento |
| PV5 | Ordem de Compra |
| PV6 | Quantidade (`MQTE`) |
| PV7 | Valor Total (antes de IPI/ICMS embutidos — vira `MVAL`/`EVR_ATU` após ajustes) |
| PV8 / PV9 | Rua / Box de destino (`MRUA`/`MBOX`) |
| PV10 / PV11 | IPI / ICM |
| PV12 / PV13 | Número / Data do Documento Externo (`MDOCEXT`/`MDTEXT`) |
| PV14 | `.T.` para "NF devoluções emitidas sem receber o produto" (não grava estoque) |
| pvk | NOP (natureza de operação) |
| pvz | Código de Referência Simbólica (override de `MDOCTIP`; se vazio usa `ECADMOV->TREF`) |
| pvdt | Data do lançamento (default `Date()`) |
| pCodFor | Código da autorizada onde o produto está sendo movimentado (fallback: PV3) |
| pcChaveOrigem | Chave da nota de origem, usada em operações "QR" para achar `MedMovel` |

(Fonte: `ganlib1.prg:4060-4094`.)

### Fluxo passo a passo

1. **Posiciona `ECADMOV` por `PV2`** (`SELE ECADMOV; SEEK PV2` — `ganlib1.prg:4124-4125`). **Não há
   tratamento de "não encontrado"**: se `PV2` não existir em `ECADMOV`, a função segue usando os
   campos do último registro posicionado (comportamento não determinístico). **[INFERÊNCIA]** —
   risco real de corrupção silenciosa de dados se um tipo de movimento inválido for passado; a
   reescrita em Java deve **falhar explicitamente** (exceção) quando o tipo de movimento não
   existir em vez de repetir esse comportamento.
2. **Determina rua/box padrão** por tipo de movimento quando `PV8+PV9` vêm vazios: para os tipos
   `SC, EQ, TD, QR, WF, WD, WB, TK, BW, KT, TO, OT` o padrão é rua `"D"` (danificado); em outros
   casos, rua `"A"` box `"01"` (`ganlib1.prg:4099-4104`). Regras especiais adicionais: `T3` força
   rua `"T"` (`ganlib1.prg:4107-4110`); `6C`/`6D` forçam rua `"X"` (`ganlib1.prg:4113-4117`); se já
   existir saldo na rua `"A02"` (`QLOC`) e o movimento for de saída, força `A/02`
   (`ganlib1.prg:4130-4133`, comentário "Projeto Plataforma i+5.0").
3. **Calcula o valor da movimentação (`PV15`)**: se o tipo de movimento é compra (`TC_COMP`) ou
   venda (`TC_VEN`), ajusta `PV7` somando IPI quando a conta de débito de IPI coincide com a de
   débito de mercadoria, e subtraindo ICM quando a conta de débito de ICM é diferente
   (`ganlib1.prg:4139-4152`). Em seguida, se o produto já existir em `ESTOQ` (`LOC_REG` bem-sucedido
   e regua `_PR33681` desligada), o valor unitário é recalculado por **`MedMovel()`** (custo médio
   móvel — ver seção própria) e multiplicado pela quantidade (`ganlib1.prg:4185-4195`).
4. **Grava o registro em `EMOVIMTO`** (`ADD_REC` + `REPL`, `ganlib1.prg:4224-4230`), **exceto**
   quando o produto pertence a um grupo de serviço (`_servicos`/prefixo `"99"`) ou o tipo é `"T3"`.
   Campos gravados: `MEMP, MFIL, MCOD, MMOV, MDT, MCODFC, MDOCTIP (= ECADMOV->TREF se pvz vazio),
   MDOCN, MOC, MFUNC (= ECADMOV->TFUNC, ou 'S' se TFUNC vazio!), MUSER, MQTE (=PV6, sem normalizar
   sinal), MVAL (=PV15), MRUA, MBOX, MSERIE` e, se houver mais de 11 parâmetros, `MDOCEXT`/`MDTEXT`.
   Antes de gravar, chama `LogRuaTodas()` (log de diagnóstico opcional, ativado pela régua
   `_LOG_RUA_TODAS`, `ganlib1.prg:82135-82148`).
5. **Atualiza `ESTOQ`** (quando não é item de serviço e `!ECADMOV->TC_EST`, isto é, quando o tipo de
   movimento **conta para o estoque** — `TC_EST=0`/`.F.` conta, confirmando a regra já registrada em
   `data-model/04-...md` a partir de `calc_estdia.prg`):
   - `EQTE_ATU := IF(MFUNC=='E', EQTE_ATU+PV6, EQTE_ATU-PV6)` — mesma convenção de sinal do restante
     do sistema (entrada soma, saída subtrai), mas **atenção**: `PV6` é usado exatamente como o
     chamador o passou, **sem `ABS()`** — ver alerta na seção "Convenção de sinal" abaixo.
   - `EVR_ATU` segue a mesma fórmula com `PV15` (valor).
   - `ECONS` é incrementado quando o tipo de movimento está em `VM_MF_VF_N1` (consumo de venda).
   - As colunas por rua (`edemo`=M, `eloci`=I, `elocj`=J, `elock`=K, `elocp`=P, `elocq`=Q,
     `elocb`=B, `elocv`=V, `elocu`=U, `edanif`=D) são incrementadas/decrementadas **apenas quando
     `emov->mrua` coincide com a rua daquela coluna** (`ganlib1.prg:4266-4284`).
   - `EMED_ATU`/`EMED_INI` são **recalculados a cada movimento** como `EVR_ATU/EQTE_ATU` e
     `EVR_INI/EQTE_INI` (`ganlib1.prg:4278-4279`) — ou seja, o preço médio não é armazenado
     incrementalmente por uma fórmula de média móvel simples, é **sempre derivado da razão
     valor/quantidade corrente** no instante da gravação.
   - `edt_ent`/`edt_sai` só são atualizados se o tipo de movimento **não** estiver nas listas de
     exclusão de transferência interna (`TB QR RD QS EQ TR IE WF BW KT OT` para entrada;
     `TS T5 GS SC TA TD TR IS WC WD TW T7 TJ T8 WB TK TO U3` para saída) — mesmas listas usadas em
     `cor_est3.prg` (`UltimaEntrada`/`UltimaSaida`, ver seção própria).
   - `edtpricm` (data da primeira compra) é definida via `PrimeiraMovEstoq()` na primeira vez.
   - Regras específicas Dyson/"Imposto sobre Encomenda" (`ebcmipi`, `emedipi`, apuração de IPI,
     `Dyson_Grava_Apura_IPI`) — específicas de um projeto de importação, fora do escopo central de
     estoque; citadas apenas para não serem confundidas com a regra geral.
   - Se `ECADMOV->TC_TER` (movimento "de terceiros"/consignação): atualiza também `EQTT_ATU`/
     `EVRT_ATU` (totais "de terceiros", sinal invertido — soma em saída, subtrai em entrada,
     `ganlib1.prg:4356-4359`) — contrapartida de uma posição de estoque de terceiros mantida à
     parte da posição própria.
   - Ao final, chama **`VerificaEstoqueNegativo(1)`** (`ganlib1.prg:4402`, `ganlib1.prg:4548-4606`):
     se `estoq->eqte_atu < 0` e a régua `_LOG_ESTOQ_NEGATIVO='TRUE'`, acumula o item num array
     estático; depois (chamado externamente com `nAcao=2`) grava uma linha em
     `log_estoque_negativo` com filial/nota/cliente/pedido/sku/estoque resultante/callstack — é um
     **log de auditoria de estoque negativo**, não um bloqueio: a venda/movimento prossegue mesmo
     que o saldo fique negativo.
6. **Atualiza `ESTOQLOC` (`QLOC`)**: posiciona por `EEMP+EFIL+MCOD+MRUA+MBOX`, cria a linha via
   `LOC_REG()` se não existir (ver função abaixo) e aplica a mesma fórmula de sinal em `LQTE_ATU`
   (`ganlib1.prg:4373-4394`). Há um bloco `TRY/CATCH` com fallback para o caminho DBF nativo caso a
   consulta SQL falhe (`ganlib1.prg:4364-4394`) — evidência de que a tabela convive em migração
   parcial DBF→Oracle, como já registrado no modelo de dados.
7. **Atualiza `ELOCAL`** (cubagem por rua/box: `LCUBIC_US += PV6 * MAT->MC3` com o mesmo sinal
   E/S) — controle de volume físico ocupado, tangencial ao escopo de quantidade/valor.
8. **Casos especiais de transferência para armazém externo/Metropolitana** (`RK`, `RW`, `CK`,
   `RV`, `EZ`, e a rua `"2G"`+`"CK"` do operador logístico Fast Shop): a função gera **um segundo
   registro em `EMOVIMTO`** com `MFUNC` invertido (`IF(TFUNC='E','S','E')`) e `MMOV` recodificado
   (`"C9"`/`"R9"`/o próprio `PV2`), simulando uma contrapartida de saída/entrada em rua `"T"` (ou
   `"M"`), e ajusta `ESTOQ->ELOCT`/`QLOC->LQTE_ATU` na direção oposta (`ganlib1.prg:4412-4498`).
   **[INFERÊNCIA]** é um mecanismo de "espelhamento" para representar o produto fisicamente fora do
   CD/loja (armazenagem terceirizada) sem duplicar `EQTE_ATU` na posição normal.
9. **Rastreamento de custo (`mkRCusto`/`rmRCusto`)**: quando `MFUNC=='E'`, chama `mkRCusto(...)` se
   `PV6>0` ou `rmRCusto(...)` se `PV6<=0` (`ganlib1.prg:4500-4508`) — projeto "RCusto Fase II",
   não aprofundado aqui (fora do escopo de EMOVIMTO/ESTOQ propriamente dito).
10. **Contabilização**: se `!ECADMOV->TC_EST` (ou seja, **somente quando o movimento realmente
    afeta o estoque físico**), chama `CONTAB_PRE(...)` três vezes (material, IPI, ICM) mais uma
    vez para custo, usando as contas contábeis de débito/crédito/histórico cadastradas no próprio
    `ECADMOV` (`TDEBIT/TCREDIT/TCUST/THIST`, `TDIPI/TCIPI/THIPI`, `TDICM/TCICM/THICM`,
    `TCDEB/TCCRED/TCHIST`) — confirma que `ECADMOV` também é o cadastro-mestre de lançamento
    contábil automático por tipo de movimento, não só de efeito físico (`ganlib1.prg:4510-4521`).
11. **Terceiros/consignação (`ETERC`/`ETERCMOV`)**: se `TC_TER .and. TC_QTE` e o tipo de
    "terceiro" (`TFTER`) está em `"DE"`, grava um lançamento em `ETERCMOV` e atualiza o saldo
    acumulado em `ETERC` (por produto+fornecedor) — controle de mercadoria em poder de terceiros
    (consignação/comodato), tabela satélite fora do escopo central mas alimentada pelo mesmo
    fluxo (`ganlib1.prg:4523-4543`).

(Fonte: `ganlib1.prg:4060-4546`, função completa lida integralmente.)

### `ATUAL_PEND()` — a função "irmã" que grava em `EMOVPEND`, não em `EMOVIMTO`

`ATUAL_PEND()` (`ganlib1.prg:3902-4057`) tem estrutura quase idêntica a `ATUAL_STOCK` (mesmos
parâmetros posicionais, mesmo cálculo de `PV15` via `MedMovel`/`RetCustoReposicao`, mesmas colunas
de contabilização), mas **grava o lançamento na tabela `EMOVPEND`** (`ganlib1.prg:3955-3994`), não
em `EMOVIMTO`. **[INFERÊNCIA]** — `EMOVPEND` parece ser um livro-razão paralelo para movimentações
"pendentes" (provavelmente recebimento físico ainda não conferido/lançado definitivamente), distinto
da tabela de trabalho `EPEND` usada por `cor_nfpend.prg` (que controla apenas quantidade de NF
pendente por produto/rua, alimentando `ESTOQ.NFPEND`/`ESTOQLOC.LNFPEND`). `EMOVPEND` **não consta**
em `docs-claude/data-model/04-estoque-movimentacao-wms.md` — recomenda-se levantamento dedicado de
`EMOVPEND` antes da reescrita, pois não foi possível confirmar aqui se ela é consumida por outro
processo para eventualmente "confirmar" o lançamento em `EMOVIMTO`, ou se é apenas um log paralelo.
Também atualiza `EQTT_ATU`/`EVRT_ATU` (terceiros) e, se o tipo de movimento estiver em
`RK_RW_CK`/`RV`/`EZ`, grava um registro espelho em `EMOVPEND` com `MFUNC` invertido, igual ao padrão
de `ATUAL_STOCK` (`ganlib1.prg:4000-4019`).

### Convenção de sinal — **ponto que exige validação humana antes de reimplementar**

O modelo de dados (`data-model/04-...md`) documenta `EMOVIMTO.MQTE` como "sempre positiva; sinal
decidido por MFUNC". Isso é verdade quando se **lê** `EMOVIMTO` (ex. `calc_estdia.prg`,
`cor_est3.prg`: `V1 := IF(MFUNC=='E', V1+MQTE, V1-MQTE)`). Porém, ao **gravar**, `ATUAL_STOCK`
grava `MQTE WITH PV6` **sem normalizar o sinal** (`ganlib1.prg:4226`) — quem decide se `PV6` é
positivo ou negativo é o código chamador, não a função.

Foi observado um padrão recorrente de chamada com **quantidade negada** (`rsqte*-1`) tanto dentro
do corpo da função de cancelamento de nota (`Cancela_NF`, `ganlib3.prg:11692-12720`, dentro do
intervalo de código sem nenhuma outra declaração de função entre as linhas 10464-16000, portanto
ainda dentro de `Cancela_NF` conforme já registrado em `02a-emissao-nfe-venda.md`) quanto em uma
rotina de reprocessamento em `gan_1.prg:20660-21043` (que aparece logo após uma chamada manual a
`Cancela_NF` em `gan_1.prg:20069`, já citada em `02a-emissao-nfe-venda.md` como o único ponto de
contato desse arquivo com o núcleo fiscal). Ambas chamam
`ATUAL_STOCK(cod, frsaid->stipdoc, ..., rsqte*-1, ...)` — ou seja, usam o **mesmo código de tipo de
movimento da venda original**, mas com a quantidade **negada**, deixando a lógica de sinal de
`ATUAL_STOCK` (`IF MFUNC=='E', +PV6, -PV6`) inverter o efeito líquido sobre `EQTE_ATU`.

**Isso é consistente com "lançamento inverso"** (estornar uma saída de venda vira, matematicamente,
uma soma) **somente se** o tipo de movimento de venda (`VM`/`VN`, etc.) tiver `ECADMOV.TFUNC='S'`
— o que não foi confirmado diretamente aqui (o cadastro `ECADMOV`/sua tela de manutenção não foi
localizado nos arquivos do escopo desta análise; `TFUNC` só foi observado indiretamente via uso).
**Antes de portar esta regra para Java, é necessário**: (a) extrair o `DbStruct()`/conteúdo real de
`ECADMOV` em produção (ou ao menos os valores de `TFUNC` para os tipos `VM`, `VN`, `TS`, `TE`, `DV`,
`IE`, `IS`, `TV`, `CK`, `RK` citados neste documento); (b) confirmar com o time de negócio se a
convenção "mesmo tipo de movimento + quantidade negada" é de fato o padrão único de estorno em todo
o sistema, ou se existe também estorno por tipo de movimento espelhado (ex. um `MMOV` de
cancelamento dedicado) em outras rotinas não cobertas nesta leitura.
(Fontes: `ganlib1.prg:4266-4267`; `ganlib3.prg:11692-12720`; `gan_1.prg:20660-21043`;
`data-model/04-estoque-movimentacao-wms.md` linha 112.)

---

## Catálogo de tipos de movimento observados (`ECADMOV`/`MMOV`)

`ECADMOV` não foi encontrada como tabela de cadastro (tela CRUD) em nenhum dos arquivos lidos nesta
tarefa — seus campos de controle foram inferidos exclusivamente do **uso** em `ATUAL_STOCK`,
`ATUAL_PEND` e `MedMovel`. Campos de controle identificados:

| Campo | Papel observado |
|---|---|
| `TCOD` | Código do tipo de movimento (chave, = `MMOV`) |
| `TFUNC` | `'E'` ou `'S'` — direção que `ATUAL_STOCK` usa para somar/subtrair `EQTE_ATU`/`EVR_ATU`. Default para `'S'` se vazio (`ganlib1.prg:4226`) — **[INFERÊNCIA]** fallback perigoso: um tipo de movimento com `TFUNC` não cadastrado silenciosamente vira saída. |
| `TC_EST` | Lógico. `.F.`/`0` = movimento **conta** para o saldo físico de estoque (atualiza `ESTOQ`/dispara contabilização); `.T.`/`1` = movimento **não** conta (só grava o registro em `EMOVIMTO`, sem tocar `ESTOQ`, sem contabilizar). Confirma achado do modelo de dados a partir de `calc_estdia.prg` (`AND c.tc_est = 0`). |
| `TC_TER` | Movimento "de terceiros"/consignação — atualiza `EQTT_ATU`/`EVRT_ATU` (posição separada). |
| `TC_COMP` / `TC_VEN` | Marca o tipo como compra / venda — usado para decidir se IPI/ICM entram ou saem do valor base do movimento. |
| `TC_QTE` | Combinado com `TC_TER` e `TFTER $ "DE"`, dispara gravação em `ETERC`/`ETERCMOV` (saldo de terceiros por produto/fornecedor). |
| `TREF` | Tipo de documento default gravado em `MDOCTIP` quando o chamador não informa (`pvz`). |
| `TNOPS` | Lista de NOPs/CFOPs associados ao tipo (usado em `ATUAL_PEND` para decidir se aplica preço médio ou custo de reposição). |
| `TDEBIT/TCREDIT/TCUST/THIST`, `TDIPI/TCIPI/THIPI`, `TDICM/TCICM/THICM`, `TCDEB/TCCRED/TCHIST` | Contas contábeis de débito/crédito/histórico para material, IPI, ICM e custo — usadas por `CONTAB_PRE()`. |
| `TFTER` | Tipo de terceiro (valores observados: `"D"`/`"E"`). |

### Códigos de `MMOV` observados e seu papel (evidência indireta — via listas de exclusão/inclusão no código, não via cadastro)

| Código(s) | Papel observado | Evidência |
|---|---|---|
| `VM`, `VN` | Venda balcão/normal (saída de venda) | `cor_nfpend.prg:139` (`at(frsaid->stipdoc,"VM_VN")>0`) |
| `DV`, `DW`, `RR`, `D5`, `N4`, `W2`, `RO` | Devolução de venda (entrada por devolução) | `trocas.prg:11529,11572,11588,11784,11794` |
| `TB`, `QR`, `RD`, `QS`, `EQ`, `TR`, `IE`, `WF`, `BW`, `KT`, `OT` | Movimentos de **entrada** que não contam como "última entrada real" (transferência/ajuste interno) | `cor_est3.prg:580` |
| `TS`, `T5`, `GS`, `SC`, `TA`, `TD`, `TR`, `IS`, `WC`, `WD`, `TW`, `T7`, `TJ`, `T8`, `WB`, `TK`, `TO`, `U3` | Movimentos de **saída** que não contam como "última saída real" (transferência/ajuste interno) | `cor_est3.prg:605`; `ganlib1.prg:4283` |
| `IE` / `IS` | **Ajuste de inventário** (entrada/saída de ajuste, gerado por contagem física — `QAJUSTE`), sempre com `MDOCN` fixo em **`999988`** (número de documento sentinela para ajuste de inventário) | `gan_1.prg:66452,66487,72391,72426` |
| `TV` | Transferência interna entre ruas `A`↔`I` (usada por `despack.prg` para rebalancear estoque negativo), com `MDOCN` fixo em **`999999999`** (sentinela de transferência entre ruas, ignorado no cálculo de "última entrada/saída" por estar acima do limite testado em `cor_est3.prg:419,581,606`) | `despack.prg:372-381` |
| `RK`, `RW`, `CK` | Transferência para armazenagem externa/Metropolitana — gera lançamento espelho `C9`/`R9` | `ganlib1.prg:4001,4413-4424` |
| `RV`, `EZ` | Outro tipo de movimento espelhado em rua `M` | `ganlib1.prg:4010-4019,4450-4471` |
| `Q9` | Saída para operador logístico externo (filial `"2G"`) | `ganlib1.prg:4472-4498` |
| `TE`, `WE`, `QT`, `WF` | Entrada por transferência entre filiais/CD (mapeada a partir do tipo de saída de origem `TS/T5`, `WC`, `TQ`, `WD`) | `gan_1.prg:33393,33398` |
| `TZ`, `T1`, `CM`, `6C`, `6D`, `WT`, `7T`, `JT`, `8T` | Movimentos ligados ao regime de "Imposto sobre Encomenda" (importação, projeto Dyson) | `ganlib1.prg:4318-4353` |
| `DC` | Pedido de compra (não NF) — pode forçar rua `I` | `ganlib1.prg:4215-4219` |
| `T3` | Movimento sem gravação em `EMOVIMTO`/`ESTOQLOC` normal (tratamento à parte, rua `T`) | `ganlib1.prg:4107-4110,4198,4231,4383` |

**[INFERÊNCIA]** Esta tabela é uma reconstrução parcial a partir de usos espalhados, não do
cadastro `ECADMOV` em si — provavelmente existem dezenas de outros códigos não observados nos
arquivos lidos nesta tarefa. Recomenda-se extrair o conteúdo completo de `ECADMOV` (via
`SELECT * FROM ECADMOV` em produção/homologação) como fonte de verdade antes de codificar o enum
de tipos de movimento em Java.

---

## Cálculo de custo médio móvel (`MedMovel()`, `ganlib3.prg:65850-65993`)

Função central chamada por `ATUAL_STOCK`/`ATUAL_PEND` para determinar o valor unitário de um
movimento quando o produto já tem saldo em `ESTOQ`. Regras, em ordem de prioridade:

1. **Entradas "reais" de compra** (`ECADMOV->TFUNC='E'` e tipo em `_medmov_mov` da régua, ou nos
   tipos fixos `QR, W8, J8, B8, K8, O8`): delega para `medmovel_entrada()` (não lida em detalhe
   aqui — fora do escopo de estoque físico, é uma função de precificação de entrada).
2. **Movimentos de transferência entre filiais recebidos (`TW, T7, WB, 71, 72, 74, 77, 79`)**: usa
   o custo médio já calculado na nota de origem (`erecomp->remedmovel` ou `frscomp->rsmedmovel`),
   propagando o custo da filial de origem para a filial de destino — **a média móvel não é
   recalculada do zero na filial destino, é herdada da origem**.
3. **Fallback 1**: se `estoq->emed_atu > 0`, usa esse valor diretamente (preço médio já vigente).
4. **Fallback 2 (regime especial, `cFilEstReg()`)**: soma todo o histórico de `EMOVIMTO` do produto
   (`MVAL/MQTE`) sem considerar saldo inicial — **[INFERÊNCIA]** parece ser um caminho de
   contingência para filiais em "regime especial" que ainda não têm `emed_atu` populado.
5. **Fallback 3 (método "já existente"/legado)**: reconstrói a média móvel ponderada a partir do
   saldo de fechamento mensal (`ESTOQ.EQTE_INI`/`EMED_INI`, via `SPARAMTO.PFECH_A/PFECH_M`) e
   percorre `EMOVIMTO` desde a data de fechamento, recalculando a média ponderada movimento a
   movimento: `nMedMov := (nMedMov * ABS(nSaldo) + mval) / (ABS(nSaldo) + mqte)`, atualizando
   `nSaldo` por `MFUNC`. **Esta é a fórmula clássica de custo médio ponderado móvel** (weighted
   average cost) — cada novo movimento recalcula a média com base no saldo acumulado até então.
6. **Fallback final**: se `nMedMov` continuar zero, usa `RetCustoReposicao()` (custo de reposição
   cadastrado do produto) — não aprofundado aqui (tabela de preços, fora do escopo de estoque).

**Nota de performance**: o Fallback 3 (método legado) varre `EMOVIMTO` por `DbSetOrder(3)` —
respeita a regra de índice já documentada no modelo de dados. Já o Fallback 2 (regime especial),
quando não migrado para Oracle, também usa índice 3, mas a query SQL equivalente (`IsTableOracle`)
**não** tem `ORDER BY` fixo a menos que a régua `_PRB0040279` esteja ativa
(`ganlib3.prg:65930-65934`) — **[INFERÊNCIA]** possível inconsistência de ordenação entre o
caminho DBF e o caminho SQL quando a régua está desligada, o que pode alterar o resultado da média
ponderada dependendo da ordem de leitura dos registros (a soma ponderada *não* é comutativa em
todos os casos por causa do `ABS(nSaldo)` que muda a cada iteração). Vale confirmar com o time se
essa régua está sempre ativa em produção.

(Fonte: `ganlib3.prg:65850-65993`, função lida integralmente.)

---

## Momento exato da baixa física de estoque na venda

**Achado principal**: `caixa_lib.prg` (fechamento de cupom fiscal/pedido no PDV) **não chama**
`ATUAL_STOCK` nenhuma vez (`grep -c "ATUAL_STOCK(" caixa_lib.prg` = 0) e **não grava** diretamente
em `ESTOQ->EQTE_ATU`/`bloq1`/`bloq2`/`ESTOQRES` (nenhuma ocorrência encontrada). O que `caixa_lib.prg`
de fato faz, na parte tocante a estoque, é:

- **Pack/despack de reserva de pedido** (`PackPed`, `dPackPed`, `DesPackPed`, `PackPedido`,
  `CorrigeReservados`, `packpro` — dezenas de ocorrências ao longo do arquivo): marca/desmarca a
  flag de "pacote" do item do pedido em `FCARP_CP` (tabela satélite de itens de pedido, fora do
  escopo de `EMOVIMTO`/`ESTOQ`), controlando a reserva lógica do item, não seu débito físico.
- **Baixa de voucher** (`BaixarVoucher`) e devolução de reserva vinculada (`ReservaVinculada`) —
  ligadas a crédito/voucher de troca, não a `EMOVIMTO`.
- **Chama a camada de emissão de NF** (`Gera_PKNota_Cx`, `GeraNf`, `Gera_nfe`, `GeraNFClickCollect`,
  `GeraNFServ_Automatico`) para efetivamente faturar o pedido/cupom.

É essa camada de emissão de NF — já registrada em `02a-emissao-nfe-venda.md` como não lida em
profundidade por ser parte do núcleo fiscal — que efetivamente invoca `ATUAL_STOCK` para gravar o
`EMOVIMTO` e debitar `ESTOQ.EQTE_ATU`. Evidência indireta forte: `gan_23f.prg` ("Módulo de
Faturamento e Venda Loja", segundo `02a-emissao-nfe-venda.md`) e `gan_1.prg` chamam `ATUAL_STOCK`
dezenas de vezes com `frsaid->stipdoc`/`frscomp->rscod`/`rsqte` — os mesmos campos de item de nota
de saída usados na emissão fiscal (`gan_23f.prg:52133,52987,53063,55106,55719`; `gan_1.prg:20663`
em diante).

**Conclusão para a regra de negócio**: a baixa física de estoque **não ocorre no fechamento do
cupom/pedido em si** (isso apenas reserva/empacota o item e credencia o faturamento) — ela ocorre
**no momento da emissão da NF de saída** (venda, transferência ou nota avulsa), quando o item da
nota (`FRSCOMP`) é percorrido e `ATUAL_STOCK` é chamado por item, com a quantidade do item e o tipo
de documento fiscal (`FRSAID.STIPDOC`) como tipo de movimento. **[INFERÊNCIA — validar com o time]**:
não foi possível, dentro do escopo desta tarefa (que excluiu deliberadamente o núcleo de emissão de
NF, já coberto em `02a`), confirmar a função exata dentro de `ganlib3.prg`/`gan_23f.prg` que é
chamada por `Gera_PKNota_Cx`/`GeraNf` e que efetua esse loop; recomenda-se, para a reescrita,
mapear precisamente essa cadeia de chamadas (provavelmente em `ganlib3.prg`, junto de
`Cancela_NF`) para garantir que a baixa em Java ocorra no ponto equivalente do fluxo (emissão,
não fechamento de caixa).

### `caixa_lib_old.prg` — achado sobre uso/obsolescência

`caixa_lib_old.prg` tem exatamente as mesmas funções declaradas, na mesma ordem, que
`caixa_lib.prg` (`diff` das declarações `FUNCTION`/`PROCEDURE` entre os dois arquivos não produziu
nenhuma diferença), e os únicos trechos tocando `EMOVIMTO`/`ESTOQ` são idênticos byte-a-byte aos de
`caixa_lib.prg` (mesmo texto, deslocado ~100 linhas: `caixa_lib.prg:28254-28270` ≡
`caixa_lib_old.prg:28151-28167`), além de uma única referência a `ESTOQ->` em
`caixa_lib_old.prg:44958` sem equivalente próximo em `caixa_lib.prg` na mesma vizinhança. Nenhum
arquivo `.prg` do repositório referencia `caixa_lib_old` por nome (nem chamada dinâmica por string,
nem `#include`). **[INFERÊNCIA]** `caixa_lib_old.prg` é muito provavelmente uma **cópia de backup/
versão anterior não utilizada em produção**, mantida no repositório por precaução histórica — mas
como este levantamento não teve acesso ao manifesto de build/compilação (nenhum `.rpj`/`.mak`
encontrado nesta árvore de arquivos), essa conclusão **precisa ser confirmada com o time de
build/deploy** antes de descartar definitivamente o arquivo como referência para a reescrita.
(Fonte: comparação direta de `caixa_lib.prg` e `caixa_lib_old.prg`.)

---

## Devolução/troca física — `trocas.prg`, função `gTS_Entr()` (`trocas.prg:11454` em diante)

Dentro da função gigante `PosicionaItemPedido` (`trocas.prg:9911-13522`), a sub-rotina `gTS_Entr`
("gera troca/devolução — entrada") é o ponto que **devolve fisicamente ao estoque** um item
recebido em troca/devolução de venda. Fluxo relevante (a mecânica de troca em si — geração de nota
de devolução, ficha de troca — já está coberta no modelo de dados; aqui só o lado de estoque):

1. Posiciona `ECADMOV` pelo tipo de movimento da devolução (`xmov`, tipicamente `DV`/`RO`, vindo de
   `ftrocas_nf->ntipdoc` ou do primeiro item da chave) e `EDEVPROD` (itens devolvidos).
2. Para cada item devolvido (`EDEVPROD->DCOD`), calcula `nMediaMovel` via `MedMovel(EDEVPROD->DMOV,
   ...)` — **a devolução entra no estoque pelo custo médio móvel recalculado, não pelo valor
   original da venda** (`trocas.prg:11527-11533`).
3. Se `ESTOQ` ainda não tem linha para o produto na filial, cria uma (`add_rec`) com
   `emed_atu := nMediaMovel` (ou `edevprod->dunit/3` se a média sair negativa — fallback
   heurístico sem justificativa documentada no código, **[INFERÊNCIA]** provável proteção contra
   divisão por saldo zero/negativo) (`trocas.prg:11540-11549`).
4. Grava o registro em `EMOVIMTO` **diretamente** (não via `ATUAL_STOCK`/`ATUAL_PEND` — é uma
   gravação manual paralela com a mesma estrutura de campos): `MFUNC WITH
   IF(EMPTY(ECADMOV->TFUNC),'S',ECADMOV->TFUNC)` — mesmo fallback perigoso `'S'` já visto em
   `ATUAL_STOCK` (`trocas.prg:11648-11658`).
5. Atualiza `ESTOQ` com a mesma fórmula de sinal por `MFUNC` (`EQTE_ATU`, `EVR_ATU`, `ECONS`,
   `EMED_ATU`/`EMED_INI` recalculados, e as colunas por rua `edanif/edemo/elocp/eloci/elocj/elock`)
   — replicando manualmente a lógica central de `ATUAL_STOCK` (`trocas.prg:11671-11684`).
6. **Marcação de dano**: se a rua de destino da devolução é `"D"` (`cRua := ftrocas->rd_rua`;
   `lzy := cRua=="D"`), o item devolvido é marcado como `EDEVPROD->DTRANSP := "DANIFICADO"`
   (`trocas.prg:11740-11751`) — ou seja, a rua `D` de `ESTOQ`/`EMOVIMTO` (já documentada no modelo
   de dados como "quantidade danificada") é alimentada justamente por este fluxo de devolução
   quando o produto é recebido avariado.
7. Libera o(s) hexadecimal(is)/IMEI do produto devolvido via `DevolveHexa()`
   (`ganlib1.prg:28183` em diante) — ou mantém vinculado ao pedido M1/marketplace conforme regra
   `M1_DevolveHexa_trocas`.
8. **Ao final, chama `SelEstoq(ESTOQ->eemp, ESTOQ->efil, ESTOQ->efab+ESTOQ->ecod)`**
   (`trocas.prg:11754`), com o comentário original `// CH0140514 Estoque Negativo devido
   Devolucao no Ato - saquino - Abr/2017` — ou seja, esta chamada foi adicionada especificamente
   para **corrigir um bug conhecido de estoque negativo** causado pela sequência de gravações
   manuais acima. Ver seção "`SelEstoq` — função não localizada" abaixo: **não foi possível
   localizar a definição de `SelEstoq` nos arquivos desta árvore** para confirmar exatamente o que
   ela recalcula.

(Fonte: `trocas.prg:11454-11769`, lido em profundidade dentro da função `PosicionaItemPedido`.)

---

## `despack.prg` — rebalanceamento de ruas e liberação de reserva (lido integralmente)

Job em background (`CH0135755 - Estoque Negativo`) que corrige duas situações, produto a produto
(todos os produtos de `ESTOQ` com alguma alocação — `VerSeTemAlocacao()`, que testa
`eqte_atu/nfpend/bloq1/bloq2/edanif/edemo/eloc*` todos diferentes de zero):

1. **Rua negativa por desbalanceamento `A`↔`I`**: se a rua `A` (disponível loja) ou `I` (disponível
   internet) fica negativa enquanto a outra tem saldo positivo, gera uma **TV (Transferência entre
   Ruas)** — grava `EMOVIMTO` com `MMOV := "TV"`, `MDOCTIP := "TR"`, **`MDOCN := 999999999`**
   (sentinela — ver tabela de tipos de movimento), par de lançamentos `S`/`E` nas ruas de
   origem/destino, valorizados pela média móvel corrente (`ObtemMediaMovel()`), e ajusta
   `QLOC->LQTE_ATU` das duas ruas em `EmissaoDasTVs()` (`despack.prg:354-399`). **Esta função grava
   `EMOVIMTO`/`ESTOQLOC` diretamente**, sem passar por `ATUAL_STOCK` — nota-se que **não** atualiza
   `ESTOQ->EQTE_ATU` (a TV é só uma realocação entre ruas da mesma filial, saldo total não muda),
   apenas chama `SelEstoq()` ao final para "normalizar rua(s)".
2. **Saldo "S" (calculado como disponibilidade de rua `A`) negativo com reserva pendente**: quando,
   mesmo após o rebalanceamento acima, ainda há falta e existe reserva de pedido (`bloq2>0`) ou
   reserva técnica (`bloq1>0`, só se a régua `_DESPACK_INTERNET='SIM'`), o job **"despacota"**
   (remove a marcação de pack) itens de pedidos mais recentes primeiro (`DESCEND` na lista ordenada
   por prioridade de tabela de venda — `92 > 62 > 74 > LC > outras`, depois internet antes de
   loja): `TiraPackItemPedido()` desmarca `FCARP_CP->dPack()` (não mexe em `EMOVIMTO`/`ESTOQ`, é
   reserva lógica de pedido) e `TiraReservaTecnica()` chama `ApagaReservaTecnica("D")`
   (`ganlib1.prg`, não lida em profundidade — fora do escopo desta tarefa, mas é a contraparte de
   liberação de `ESTOQRES`).
3. `QtdRuas()`/`QtdDisp()` calculam a quantidade "disponível" por rua descontando reservas — a
   função `QtdDisp()` **não foi localizada como definição** nos arquivos varridos nesta tarefa
   (provavelmente em `ganlib1-6.prg` fora do trecho grepado, ou em arquivo fora desta árvore) —
   **[INFERÊNCIA]** por uso, parece ser `QLOC->LQTE_ATU - (LBLOQ1+LBLOQ2 quando aplicável)`.
4. Tratamento especial de filial: em Cajamar (filial de registro `cFilEstReg()`), desconta o saldo
   de Cajamar II (`cCdSp()`) do cálculo de disponibilidade (`despack.prg:740-747`) —
   **[INFERÊNCIA]** duas filiais fisicamente próximas compartilhando lógica de estoque consolidado
   para fins de despack; não aprofundado.
5. Antes de tudo, na primeira execução do dia, roda `ApagaItensDuplicados()` — deduplica linhas de
   `FCARP_CP` (mesmo pedido/tabela/produto/quantidade/preço repetidos em sequência), delas
   descontando também via `ApagaPedidoUf()` — limpeza de dados, não movimentação de estoque em si.

(Fonte: `despack.prg` completo, 749 linhas.)

---

## `cor_est3.prg` — reconciliação em lote `ESTOQ`/`ESTOQLOC` a partir de `EMOVIMTO` (lido integralmente)

Job batch (roda por filial ou grupo de filiais — CDs, lojas, lojas por região de SP) que
**recalcula do zero** os saldos de `ESTOQ`/`ESTOQLOC` a partir da soma de `EMOVIMTO` desde a data
do último fechamento mensal (`SPARAMTO.PFECH_A/PFECH_M`) — é a rotina de **reconciliação/correção**
mencionada no `data-model/04-...md`. Passos:

1. Remove duplicidade de `ECADMAT` (cadastro de material) e linhas de `ESTOQ` com `EFAB='99'`
   (grupo de serviço/kit, não é produto físico).
2. Recria `EPEND` (pendências), `ESTOQ` e `ESTOQLOC` como tabelas **temporárias em memória**
   (`Query(..., RandNomOra(...))`) só com os dados da filial em processamento, indexadas
   localmente — evita bloquear as tabelas reais durante o recálculo pesado.
3. Para cada linha de `ESTOQ` da filial: soma o `EPEND` (NF pendente) por rua/box, cria linhas
   faltantes em `ESTOQLOC` a partir de ruas que aparecem em `EPEND` ou em `EMOVIMTO` desde a data
   de fechamento mas não existem ainda em `ESTOQLOC`, e **remove** linhas de `ESTOQLOC` cuja
   rua/box não tem nenhum movimento em `EMOVIMTO` no período — isto é, `ESTOQLOC` é tratado como
   **totalmente derivado** de `EMOVIMTO` (fonte de verdade), não como dado independente.
4. Para cada rua/box de `ESTOQLOC`, soma todos os movimentos de `EMOVIMTO` (`MFUNC, MMOV, MQTE,
   MDOCN, MVAL, MDT`) desde o fechamento, ordenados por `sr_recno`, e recalcula: `LQTE_ATU`
   (saldo por rua, considerando movimentos cujo tipo tem `TC_EST=0`/não conta é implicitamente
   ignorado — o código verifica `!ecadmov->TC_EST` antes de somar, `cor_est3.prg:417-427`),
   `V1`/`V2` (quantidade/valor totais, **ignorando `MDOCN>=999999999`**, isto é, ignorando
   transferências internas entre ruas — mesmo sentinela usado por `despack.prg`), e, se
   `ECADMOV->TC_TER`, `V5`/`V6` (totais de terceiros, com sinal invertido: soma em saída, subtrai
   em entrada — mesma regra de `ATUAL_STOCK`).
5. **Efeito colateral interessante**: ao percorrer os movimentos, se encontra um `MFUNC` que não é
   `"S"` nem `"E"` (dado corrompido/histórico), **corrige o registro em `EMOVIMTO`** para o
   `TFUNC` correto do `ECADMOV` correspondente (`UPDATE emovimto SET MFUNC = ECADMOV->TFUNC WHERE
   sr_recno = ?`, `cor_est3.prg:407-416`) — evidência direta de que `MFUNC` já foi gravado
   incorretamente em produção em algum momento, e esta rotina de correção existe para saná-lo
   silenciosamente durante a reconciliação.
6. Sobra residual (`vx1`, a diferença entre `EQTE_INI` original e a soma das quantidades iniciais
   por rua) é jogada na rua `"A"` box `"01"` como ajuste de `LQTE_INI` — **[INFERÊNCIA]** mecanismo
   de fechamento de diferença de arredondamento/rua não mapeada, comentário original: `RFS36907
   SP01 - Ajuste pq caiu tela em homologacao`.
7. Recalcula `EQTE_ATU/EVR_ATU/EMED_ATU/EQTT_ATU/EVRT_ATU/EDEMO/EDANIF/EDT_ENT/EDT_SAI/
   ELOCI/ELOCJ/ELOCK/ELOCP/ELOCB/ELOCV/ELOCQ/NFPEND` em `ESTOQ` a partir da soma agregada acima,
   e propaga `EDT_ENT`/`EDT_SAI` para `ECADMAT.MDTUCP`/`MDTUVEN` (datas de última
   compra/venda do cadastro de material) via `AtualizaEcadMat()`, mas **só se a nova data for
   posterior** à já cadastrada (`cor_est3.prg:630-641`) — nunca retrocede a data.
8. `UltimaEntrada()`/`UltimaSaida()` (funções auxiliares, `cor_est3.prg:571-614`) calculam a data do
   último movimento real (excluindo as mesmas listas de tipos de transferência interna já citadas
   na tabela de tipos de movimento, e excluindo `MDOCN>=99999999`).

**Conclusão de negócio**: `cor_est3.prg` confirma que `EMOVIMTO`, filtrado por `ECADMOV.TC_EST=0` e
por `MDOCN < 999999999` (para totais gerais) ou `< 99999999` (para datas de última movimentação),
somado ao saldo de fechamento mensal em `ESTOQ` (`EQTE_INI`/`EVR_INI`), **é a fonte de verdade**;
`ESTOQ.EQTE_ATU`/`ESTOQLOC.LQTE_ATU` são caches/projeções que podem divergir (por bug, concorrência,
ou falha de rotina) e por isso existe esta rotina de recálculo completo, presumivelmente executada
periodicamente ou sob demanda quando divergências são detectadas.
(Fonte: `cor_est3.prg`, 642 linhas, lido integralmente.)

---

## `cor_nfpend.prg` — pendência de NF (`EPEND`) e sincronização de `NFPEND` (lido integralmente)

Job batch que mantém a fila de "notas fiscais pendentes de expedição/baixa" (`EPEND`, alimentada
em outro lugar não coberto por esta tarefa — provavelmente na emissão da NF, marcando o item como
"a caminho") e propaga a soma de quantidades pendentes por produto/rua para
`ESTOQ.NFPEND`/`ESTOQLOC.LNFPEND` (o campo já documentado no modelo de dados como "quantidade em
NF pendente"). Passos:

1. **Passo 1 — expurgo de pendências já resolvidas**: para cada linha de `EPEND`, verifica em
   `FRSAID` se a nota já foi expedida (`sdtsai` preenchido, `scanc`, `snfentr>0`, `sdtee`
   preenchido, ou `sromaneio>0`) e, se sim (e não houver filial de operador logístico —
   `fil_oplog` vazio), **deleta a linha de `EPEND`** via `deleta_epend()`. Nota: notas fiscais
   emitidas há **menos de 5 minutos** são propositalmente ignoradas
   (`ElapTime(frsaid->shrdoc,Time()) < "00:05:00"`) — **[INFERÊNCIA]** janela de tolerância para
   evitar corrida entre a emissão da NF e a consolidação assíncrona de `EPEND`. Se a nota ainda não
   foi expedida mas há devolução parcial (`FRSDV`) já processada (`ERENT` não cancelado), também
   expurga. Se a nota nem existe em `FRSAID` e a pendência está há mais de 5 minutos sem
   `phrnf` preenchido, expurga também.
2. **Passo 2 — "retira" (cliente retira na loja) e baixa automática**: verifica se o pedido é do
   tipo retira (`EhRetira()`) via `FCPED_CP`/`FCPED_AT`, ou se a nota tem romaneio de expedição
   (`sromaneio>0`) ou é de um cliente "CONSUMIDOR" final em vendas de balcão (`VM_VN`). Quando
   aplicável (`lBaixar` ou `lRetira`), **atualiza `FRSAID.sdtsai`/`sdtee`/`shrdoc`** (marca a nota
   como saída/entregue) e `FCPED_CP.dtransp/ddtsai` — **isto não mexe diretamente em
   `EMOVIMTO`/`ESTOQ`**, é a baixa logística/documental da nota, mas é o gatilho que faz a nota
   "sair da fila de pendência" e, por consequência, deixar de contar em `NFPEND` na próxima
   consolidação. Dispara também webhook de rastreio (`WebHook_PickPack`, evento
   `orderInvoiced/orderWithDraw` para retira, `orderDispached/orderDelivered` para entrega) e envia
   mensagem de tracking (`GAN_Monta_String_Track_Caixa`, código `T00590` retira / `T00560`
   entrega).
3. **Consolidação de `NFPEND`/`LNFPEND`**: soma `EPEND.PQTE` agrupado por produto (e por produto+rua
   para `ESTOQLOC`), e faz `UPDATE` em `ESTOQ.NFPEND`/`ESTOQLOC.LNFPEND` **apenas quando o valor
   calculado diverge do gravado** (comparação explícita antes do `UPDATE`, para minimizar
   escrita/lock). O bloco final (`cor_nfpend.prg:301-352`) faz essa comparação via `LEFT JOIN`
   SQL entre `ESTOQ`/`ESTOQLOC` e `EPEND` agregada, filial a filial, e corrige qualquer divergência
   — é a mesma filosofia de reconciliação de `cor_est3.prg`, mas focada apenas no campo `NFPEND`.
4. **Log de deleção de `EPEND`** (`LOG_DELETA_EPEND`, controlado pela régua `_LOG_DELETA_EPEND`):
   grava empresa/filial/NF/série/tipo de documento/produto/rotina para toda exclusão de pendência
   — auditoria de quando/por que uma pendência saiu da fila (`deleta_epend()`,
   `cor_nfpend.prg:361-392`).

(Fonte: `cor_nfpend.prg`, 421 linhas, lido integralmente.)

---

## `cor_nf_emovimto.prg` — inclusão manual/corretiva de NF em `EMOVIMTO` (lido integralmente)

Tela interativa (não batch) para um operador incluir manualmente em `EMOVIMTO` os itens de uma nota
fiscal de entrada (remito) ou saída que, por algum motivo, não geraram o lançamento automaticamente
— é uma **ferramenta de correção manual**, coerente com o nome da pasta `PROBLEMASEMELHORIAS`.

- **Entrada** (`lcTipo = "E"`): busca `ERENT` pela chave empresa+filial+remito; **rejeita** remitos
  com `TTIPDOC $ 'MD'` com o alerta literal `"TIPO DE MOVIMENTO NAO PERMITID !"` seguido de `quit`
  — **[ACHADO DE ROBUSTEZ]** `quit` em Harbour/xHarbour **encerra o processo inteiro**, não apenas
  a tela/loop atual; num programa interativo isso derruba a sessão do operador sem salvar nada
  pendente. A reescrita em Java deve tratar isso como uma validação que **recusa a operação** (ex.
  exceção de negócio), nunca como um "encerrar aplicação". Lista os itens de `ERECOMP` (itens do
  remito) e, após confirmação, **grava um registro em `EMOVIMTO` por item** com `MFUNC := "E"`,
  `MDOCTIP := "NE"`, `MVAL := REMEDMOVEL * REQTE` (valor pelo custo médio móvel já calculado na
  nota original, não recalculado aqui), `MRUA/MBOX` a partir de `FRSCOMP` (item da nota de saída
  original que gerou o remito) ou `"A"/"01"` como fallback. **Antes de gravar**, se a média móvel
  do item (`REMEDMOVEL`) for menor que 1, **aborta com `quit`** e o alerta literal `"A MEDIA MOVEL
  NAO FOI CALCULADA, O PROCESSO NAO PODE SEGUIR"` (mesmo problema de robustez do `quit` acima) —
  regra de negócio: **não é permitido lançar entrada em `EMOVIMTO` sem custo médio móvel válido**.
  Evita duplicidade checando se já existe `EMOVIMTO` com a mesma chave (`MEMP+MFIL+MCOD+MMOV+
  DTOS(MDT)+MDOCN` — o índice 01 de `EMOVIMTO`) antes de inserir.
- **Saída** (`lcTipo = "S"`): busca `FRSAID` pela chave empresa+filial+número+série; se não achar,
  alerta literal `"Nota fiscal nao encontrada"`. Lista itens de `FRSCOMP`, e após confirmação grava
  `EMOVIMTO` por item com `MFUNC := "S"`, `MDOCTIP := "NS"`, `MVAL := RSMEDMOVEL * RSQTE`, mesma
  checagem de duplicidade pela chave do índice 01.
- Em ambos os casos, **grava diretamente na tabela `EMOVIMTO`** (`emov->(dbAppend())` com todos os
  campos) — **não passa por `ATUAL_STOCK`**, e por isso **não atualiza `ESTOQ`/`ESTOQLOC`** —
  é só a criação do registro de movimento; a atualização do saldo (`EQTE_ATU` etc.) precisaria vir
  de uma rodada posterior de `cor_est3.prg` (reconciliação) para refletir no saldo. **[INFERÊNCIA]**
  isso é coerente com a natureza da ferramenta: ela resolve a *ausência do lançamento*, e o saldo é
  resincronizado depois pela rotina de reconciliação em lote.
- Grava log de auditoria (arquivo `cor_emovimto.log`/`cor_emovimtog`) para toda inclusão:
  empresa;filial;data;hora;usuário;função;documento;série;produto.

(Fonte: `cor_nf_emovimto.prg`, 374 linhas, lido integralmente.)

---

## Consistência `EMOVIMTO` × `ESTOQ` — mecanismos de reconciliação

Resumo consolidado dos mecanismos encontrados (todos já detalhados acima):

1. **`cor_est3.prg`** — recálculo em lote e completo de `ESTOQ`/`ESTOQLOC` a partir da soma de
   `EMOVIMTO` desde o fechamento mensal, por filial; é o mecanismo "pesado"/definitivo.
2. **`cor_nfpend.prg`** — reconciliação focada apenas em `NFPEND`/`LNFPEND` (quantidade de nota
   pendente), comparando `EPEND` agregada com o valor gravado em `ESTOQ`/`ESTOQLOC` e corrigindo
   divergências.
3. **`SelEstoq(...)` — função não localizada nos arquivos desta análise.** É chamada em pontos
   pontuais logo após sequências de gravação manual de `EMOVIMTO`/`ESTOQ` fora de `ATUAL_STOCK`
   (`trocas.prg:11754`, `despack.prg:389`, e também em `cgigan_metodo.prg`, `gan_1.prg`,
   `ganlib1-4.prg`, `libintegra.prg`, `libintegrator.prg`, `res_tecn.prg` — 17 ocorrências de
   chamada ao todo), sempre como um "normalizador pontual" (recalcula/corrige o saldo de **um**
   produto/filial específico, ao contrário de `cor_est3.prg` que roda em lote para todos). A busca
   por `^(STATIC )?FUNCTION SelEstoq` em **todos** os `.prg` desta árvore não encontrou nenhuma
   definição — **a função não existe no conjunto de arquivos fornecido para esta tarefa**.
   **[PONTO PARA VALIDAÇÃO HUMANA]** antes da reescrita: localizar o arquivo-fonte real de
   `SelEstoq` (provavelmente existe em outra pasta do sistema GAN não incluída neste checkout
   `PROBLEMASEMELHORIAS/gan2`) para confirmar exatamente sua lógica de recálculo — pelo padrão de
   uso (sempre chamada logo após gravações manuais pontuais de estoque, com comentários como
   "Estoque Negativo devido Devolução no Ato"), a hipótese mais provável é que ela reproduz, para
   um único produto/filial, a mesma lógica de soma de `EMOVIMTO` que `cor_est3.prg` faz em lote —
   mas isso **não está confirmado por leitura de código**, apenas por inferência de padrão de uso.
4. **`VerificaEstoqueNegativo()`** (`ganlib1.prg:4548-4606`, dentro de `ATUAL_STOCK`) — não corrige
   nada, apenas **audita** (grava em `log_estoque_negativo`) quando um movimento deixa
   `EQTE_ATU < 0`, condicionado à régua `_LOG_ESTOQ_NEGATIVO`.
5. **`despack.prg`** — corrige especificamente desbalanceamento entre ruas `A`/`I` (não entre
   `EMOVIMTO` e `ESTOQ` de forma geral), gerando transferências internas (`TV`) e liberando
   reservas quando necessário para zerar saldos negativos "de rua".

---

## Mensagens de erro/alerta literais encontradas

| Mensagem | Onde | Contexto |
|---|---|---|
| `"Remito nao encontrado"` | `cor_nf_emovimto.prg:77` | Inclusão manual de entrada, remito não existe em `ERENT` |
| `"TIPO DE MOVIMENTO NAO PERMITID !"` | `cor_nf_emovimto.prg:82` | Remito com `TTIPDOC $ 'MD'` — seguido de `quit` (encerra o processo) |
| `"A MEDIA MOVEL NAO FOI CALCULADA, O PROCESSO NAO PODE SEGUIR"` | `cor_nf_emovimto.prg:139` | `REMEDMOVEL < 1` no item do remito — seguido de `quit` |
| `"Nota fiscal nao encontrada"` | `cor_nf_emovimto.prg:233` | Inclusão manual de saída, NF não existe em `FRSAID` |
| `"Confirma inclusao?"` (Sim/Não) | `cor_nf_emovimto.prg:120,270` | Confirmação antes de gravar `EMOVIMTO` manualmente |
| `"Favor armazenar o(s) produto(s) no endereco de pre-separacao do M1"` | `trocas.prg:11632` | Devolução de item de pedido M1/marketplace, cliente ausente |

---

## Pontos que exigem validação humana antes de reimplementar em Java

1. **Convenção de sinal em estornos** (`rsqte*-1` + reuso do mesmo `MMOV` da operação original) —
   depende do valor real de `ECADMOV.TFUNC` para os tipos de venda, não confirmado por leitura de
   cadastro. Ver seção "Convenção de sinal" acima.
2. **`ECADMOV` completo** (todos os `TCOD` cadastrados e seus flags `TFUNC/TC_EST/TC_TER/TC_COMP/
   TC_VEN/TC_QTE/TFTER` e contas contábeis) não foi localizado como tabela de cadastro nos arquivos
   lidos — o catálogo de tipos de movimento deste documento é uma reconstrução parcial por uso.
3. **`SelEstoq()`** — função chamada em 17 pontos do código mas **sem definição encontrada** nesta
   árvore de arquivos; sua lógica exata de recálculo de saldo pontual não pôde ser confirmada.
4. **`EMOVPEND`** (tabela gravada por `ATUAL_PEND`) — não documentada no modelo de dados existente;
   sua relação exata com `EPEND` (usada por `cor_nfpend.prg`) e com o fluxo de confirmação de
   recebimento não foi totalmente esclarecida nesta leitura.
5. **Cadeia exata de chamada entre a emissão de NF de venda (`Gera_PKNota_Cx`/`GeraNf`/`Gera_nfe`,
   fora do escopo desta tarefa) e `ATUAL_STOCK`** — confirmada apenas indiretamente (mesmos campos
   de item de `FRSCOMP` usados nos dois lados); recomenda-se mapear a cadeia de chamadas real em
   `ganlib3.prg` antes de decidir o ponto de corte transacional equivalente em Java (ex.: a baixa
   de estoque deve fazer parte da mesma transação atômica que a gravação da NF).
6. **Ausência de tratamento de "tipo de movimento não encontrado"** em `ATUAL_STOCK`/`ATUAL_PEND`
   (`SEEK PV2` sem checar sucesso) — comportamento a **não** replicar; a versão Java deve validar e
   rejeitar tipos de movimento desconhecidos.
7. **Uso de `quit` como tratamento de erro** em `cor_nf_emovimto.prg` (duas ocorrências) — derruba o
   processo inteiro em vez de cancelar apenas a operação corrente; não replicar esse padrão.
8. **`caixa_lib_old.prg`** — validar com o time de build se está de fato fora de uso antes de
   ignorá-lo como referência.
9. **Fallback de ordenação em `MedMovel()`** (régua `_PRB0040279`) — pode alterar o resultado da
   média ponderada dependendo do caminho DBF vs. SQL; confirmar se a régua está sempre ativa em
   produção antes de fixar a fórmula de custo médio em Java.
