# Fase 2 — Regras de Negócio: Cálculo de Impostos em Nota Fiscal de Saída

> Sistema GAN (ERP Fast Shop S.A., xHarbour/Harbour, banco Oracle). Engenharia reversa de código-fonte
> (`*.prg`, raiz `PROBLEMASEMELHORIAS/gan2`). Domínio: cálculo de ICMS, ICMS-ST, DIFAL/Partilha (EC 87/2015),
> FCP, PIS/COFINS e IBS/CBS (Reforma Tributária EC 132/2023) sobre Notas Fiscais de Venda (FRSAID/FRSCOMP).
>
> **Modelo de dados de referência:** [data-model/01-fiscal-saida.md](../data-model/01-fiscal-saida.md)
> (tabelas FRSAID/FRSCOMP). **Achados de cadastro relacionados (cliente contribuinte, etc.):**
> [00-cadastros-indice.md](00-cadastros-indice.md).
>
> **Arquivos lidos por completo:** `duas_calc_icmspro.prg`, `duas_calc_partilha.prg`, `lib_tax.prg` (3006
> linhas), `cor_media.prg`, `cor_media2016.prg`. **`libregime.prg`** (10420 linhas) foi lido por amostragem
> dirigida (grep de `FUNCTION`/`STATIC FUNCTION` filtrado por palavras-chave fiscais + leitura do corpo das
> funções candidatas). **`ganlib1.prg` a `ganlib6.prg`** (60-90 mil linhas cada) foram tratadas da mesma
> forma: grep de assinaturas de função por `icms|ipi|pis|cofins|aliq|bcalc|difal|subtrib|fcp|mva|imune`,
> seguido de leitura do corpo das funções-chave localizadas (ver "Mapa de funções-fonte" ao final).
>
> **Aviso geral de risco:** este é código fiscal brasileiro de altíssima complexidade, com dezenas de anos
> de patches pontuais (identificados por tags `RFS#####`, `PPM###`, `DMND#####`, `WDB`, `PRJ#####`) para
> exceções estaduais, convênios/protocolos de ICMS-ST, mudanças de legislação (EC 87/2015, "tese do
> século" STF RE 574.706/2021, Reforma Tributária EC 132/2023) e regras específicas de filiais/CDs
> (Cajamar, Extrema-MG, Espírito Santo, Paraíba). Cada regra abaixo cita o arquivo:linha exato. Qualquer
> trecho sem confirmação literal no código está marcado **[INFERÊNCIA]**. Dada a criticidade de compliance
> fiscal, **todas as fórmulas abaixo devem ser validadas por um contador/especialista tributário antes de
> virarem código em Java** — o objetivo deste documento é registrar fielmente o que o sistema legado faz
> hoje, não emitir um parecer sobre se o cálculo está correto perante a legislação vigente.

---

## 1. Visão geral do fluxo de cálculo (venda ao consumidor / NF de saída)

O cálculo de impostos de uma NF de saída ocorre item a item (produto de `FRSCOMP`) dentro das rotinas
gigantes de emissão de venda em `ganlib1.prg` (a função observada com o bloco de cálculo mais completo
começa perto da linha 59691 e se estende até ~61750; há pelo menos mais duas variações do mesmo bloco de
cálculo copiado/colado em outras rotinas de emissão, por volta das linhas 13800-17200 e 20300-22400 —
sinal de duplicação de lógica de negócio entre fluxos de venda de balcão, pedido de loja e devolução).
Para cada item, na ordem observada no código:

1. Determina-se a **alíquota de ICMS** aplicável (`my_aicm`/`aicm`) e o **fator de redução de base de
   cálculo** (`abc_icm`).
2. Calcula-se a **base de cálculo do ICMS "operação própria"** e o **valor do ICMS**.
3. Verifica-se se o item está sujeito a **ICMS-ST** (`TemICMS_ST`/`asubtrib`) e, se sim, calcula-se a
   **MVA**, a **base de cálculo do ST** e o **valor do ICMS-ST** (`calc_item_icmsst`).
4. Se a operação for interestadual para não contribuinte, calcula-se o **DIFAL/Partilha** (EC 87/2015)
   via `EhPartilha` + `CalcICMSPartilha`/`GravaPartilhaDetalhe`.
5. Calcula-se o **IPI** (quando aplicável).
6. Calcula-se **PIS/COFINS**, cuja base de cálculo mudou de regra ao longo do tempo (ver seção 6).
7. Se a filial/produto estiver sob o regime de **Reforma Tributária (IBS/CBS)**, os campos
   correspondentes de `FRSCOMP` são preenchidos por `lib_tax.prg` (`CalcTaxNew`).

Cada um destes passos é detalhado nas seções seguintes.

---

## 2. ICMS — Operação Própria

### 2.1 Alíquota do ICMS

A alíquota é obtida por `my_aicm(cCodpro, cUfOrig, cUfDest, ...)` (`duas_calc_icmspro.prg:403-585`) — a
mesma lógica existe, com variações, em `aicm()` referenciada a partir de `ganlib1.prg`/`ganlib5.prg`.
Regras de negócio observadas:

- **Alíquota-base "chute" antes de olhar a tabela de exceções**, usada como valor de partida
  (`duas_calc_icmspro.prg:430-438`):
  - Se a UF de origem é **RJ** → 20% **[comentário no código: "Ajuste Aliquota FECP RJ"]**.
  - Se a UF de origem é **BA** ou **GO** → 17%.
  - Caso contrário → 18%.
  - **[INFERÊNCIA]** Este valor-base só prevalece se não houver registro específico em `FICMS` (alíquota
    interestadual cadastrada por produto+UF origem+UF destino) nem em `FICM_EXC` (exceção por produto+UF).
- **Produto importado** (código de situação tributária de origem em `{1,2,3,8}`, retornado por
  `retCodSitTribOrig`) e operação interestadual: a alíquota é fixada em **4%** (Resolução do Senado
  69/2012 — alíquota interestadual para bens importados), tanto em `my_aicm` (`duas_calc_icmspro.prg:455,462`)
  quanto em `calc_item_icmsst` (`ganlib4.prg:53806-53807` via `IF Ffir=="2F"...`, e a lógica geral de
  `lImportado` em `duas_calc_icmspro.prg:104,121-125`).
- **Operação interestadual, destino ≠ origem:** procura primeiro `FICMS` por produto+UF origem+UF destino
  (`duas_calc_icmspro.prg:454-459`); se não achar, procura por UF origem+UF destino "genérico" (produto em
  branco) (`:461-467`).
- **Tabela de exceções `FICM_EXC`** (chave produto+UF, ou prefixo `99#`/`99` para famílias de produto)
  pode sobrepor a alíquota (`ficm_exc->eicm`) e/ou aplicar **redução/ampliação de base de cálculo**
  (`ficm_exc->ebc`), conforme portaria/convênio estadual (`duas_calc_icmspro.prg:521-566`).
- **Regime Especial** (`lRegEsp`) permite ignorar a exceção de ICMS-ST no cálculo do ICMS da operação
  própria, usando `ficm_exc->esubtrib` em vez de `eicm` quando aplicável
  (`duas_calc_icmspro.prg:532-534`).
- **Arredondamento específico de alíquota** — regra de negócio explícita do departamento fiscal, citada
  literalmente no comentário do código: *"conforme ata do Fiscal, máximo autorizado a aproximar em
  aproximação: até 0.02"* (`ganlib3.prg:34291-34299`, função `Round_Tx`). A alíquota efetiva (`nAliqCup`)
  é arredondada para 2 casas decimais e, se a parte fracionária resultante for **≤ 0,02**, o valor é
  **truncado para o inteiro abaixo** (ex.: 12,02% vira 12%; 12,03% permanece 12,03%). Usado quando há
  redução/ampliação de base (`ficm_exc->ebc <> 100`) — `duas_calc_icmspro.prg:537-565`.

  ```
  nAliqCup := Round(nValorOriginal, 2)
  se (nAliqCup - Int(nAliqCup)) <= 0.02 então
      nAliqCup := Int(nAliqCup)     // trunca para baixo
  fim
  ```
  Fonte: `ganlib3.prg:34291-34299` (`Round_Tx`), consumido em `duas_calc_icmspro.prg:540,543,555,558`.

### 2.2 Fator de redução de base de cálculo (`abc_icm`)

`abc_icm(cSKU, cUF_Orig, cUF_Dest, ...)` (`ganlib1.prg:2815-2911`) devolve um **coeficiente multiplicador**
(não um percentual) aplicado sobre a base de cálculo do ICMS:

```
se EBC (percentual cadastrado em FICM_EXC) está em {0, 100} → fator = 1,00  (sem redução)
senão se EBC < 100                                          → fator = (100 - EBC) / 100   (redução de base)
senão (EBC > 100)                                            → fator = EBC / 100           (ampliação/"base dobrada")
```

Casos especiais observados:
- Operação interestadual para consumidor final **não contribuinte** com redução de base cadastrada só na
  UF de origem: o fator retorna a **1** (sem redução) quando `cUF_Dest <> cUF_Orig` e não é cálculo de item
  de entrada (`ganlib1.prg:2894-2896`) — ou seja, **a redução de base cadastrada localmente não se aplica
  automaticamente a vendas interestaduais**, exceto quando há regra explícita de exceção (bloco
  `lNovoCalculo`, linhas 2838-2864, que usa `ficm_exc->ebc_7`/`ebc_12` — reduções específicas por alíquota
  interestadual de 7% ou 12%).
- Filiais `2F`/`2G` (CD Espírito Santo Atacadista) sempre usam fator = 1 (`ganlib1.prg:2898-2902`)
  **[regra de filial específica, não generalizável]**.
- Se o produto for "imune de ICMS" (`EhProdutoImuneICMS`, ver seção 9), o fator é zerado
  (`ganlib1.prg:2905-2907`).

### 2.3 Base de cálculo e valor do ICMS (operação própria)

Núcleo do cálculo, em `ganlib1.prg:59990-60138` (bloco principal de emissão de venda) e replicado com
pequenas variações em `ganlib1.prg:14978-15048` / `17024-17182` / `22064-22357`:

```
nFatorBC := abc_icm(produto, UF_origem, UF_destino, ..., aliquota_ICMS, tipo_doc, ...)

se pessoa física (scadger->rpessoa=="F") OU condição pvh5:
    // Base de ICMS passa a incluir o valor do IPI destacado (regra do art. 155 §2º XI CF/88 –
    // o IPI só é excluído da base do ICMS quando a operação é feita entre contribuintes e o
    // produto se destina a comercialização/industrialização)
    nBaseIcm        := round( (valor_produto + despesas_servico) * (1 + aliq_IPI/100) * nFatorBC , 2 )
    nBaseIcmFrete   := round( frete_item * (1 + aliq_IPI/100) * nFatorBC , 2 )
senão:
    nBaseIcm        := round( (valor_produto + despesas_servico) * nFatorBC , 2 )
    nBaseIcmFrete   := round( frete_item * nFatorBC , 2 )

nValorICMS         := round( nBaseIcm      * aliquota_ICMS / 100 , 2 )   // ICMS sobre o produto
nValorICMS_Frete   := round( nBaseIcmFrete * aliquota_ICMS / 100 , 2 )   // ICMS sobre o frete (item), calculado à parte

se aliquota_ICMS == 0:
    nBaseIcm := nBaseIcmFrete := 0   // zera a base quando não há tributação
```
Fonte: `ganlib1.prg:60036-60046` (ramo "já calculado"/reaproveitamento) e `:60048-60138` (ramo de novo
cálculo). O **frete é rateado por item** proporcionalmente ao valor de mercadoria do item sobre o total da
NF antes desse cálculo: `nFreteIt := Round((frete_NF + outra_verba)*(valor_item/total_NF), 2)`
(`ganlib1.prg:60024-60029`).

**Regra de exceção Paraíba (CD 14):** para os tipos de documento `TI`/`VI` na filial 14 (CD Paraíba), a
base de ICMS sofre uma **redução adicional em função do "tempo de uso do ativo"** (venda de ativo usado):
`nBaseIcm -= nBaseIcm * (nRedAtivo/100)` (`ganlib1.prg:60064-60068`). **[INFERÊNCIA]** parece ser uma regra
de tributação reduzida para venda de bens do ativo imobilizado usados, mas o percentual `nRedAtivo` não foi
localizado na leitura atual — precisa validação com o time fiscal.

### 2.4 Devoluções (RR/DV) e reaproveitamento do ICMS da nota original

Para tipos de movimento de devolução (`RR`, `DV`, e a regra geral `!(pv13 $ 'RR_R3')` em
`ganlib1.prg:60113-60122`), o ICMS não é recalculado do zero: é **replicado proporcionalmente** a partir do
valor gravado na NF de venda original (`frscomp->rsvr_icms`), exceto quando o tipo de documento está na
régua `_DV_SEM_FRETE_NOICMS`, caso em que o ICMS de frete é zerado:

```
se tipo_doc em _DV_SEM_FRETE_NOICMS:
    nIcmIt        := (ICMS_item_NF_original / qtde_NF_original) * qtde_devolvida
    nIcmIt_Frete  := 0
senão se tipo_doc em {RR, DV}:
    nIcmIt        := (ICMS_item_NF_original / qtde_NF_original) * qtde_devolvida
senão:
    nIcmIt        := ICMS_item_NF_original          // devolução integral
    nIcmIt_Frete  := ICMS_Frete_item_NF_original
```
Fonte: `ganlib1.prg:60113-60129`.

---

## 3. ICMS-ST (Substituição Tributária)

### 3.1 Determinação de aplicabilidade

A decisão de aplicar ICMS-ST a um item combina várias condições, centralizadas em
`TemICMS_ST(pTipDoc, pSomenteCFOP, cProduto, cUFOri, cFilOri, cUFDes, ...)` (`ganlib5.prg:33181-33224`) e
`asubtrib(pst, pstuf, lVendaInterest)` (`ganlib1.prg:2917-2941`):

- **Condição de cadastro:** existe registro em `FICM_EXC` para produto+UF com `esubtrib > 0`
  **ou** `emarg > 0` (`ganlib1.prg:2937`; `ganlib5.prg:33193,33198,33215,33217`).
- **Condição de "carga líquida"**: se o produto tem alíquota de carga líquida parametrizada
  (`ficm_exc->eclintra`), o ICMS-ST pode ser dispensado (`TemCargaLiquida`, referenciado em
  `ganlib5.prg:33191,33210,33213` e em `calc_item_icmsst` via `lIgnoraCargaLiquida`).
  **[INFERÊNCIA]** "carga líquida" aparenta ser um regime de tributação concentrada/antecipada alternativo
  ao ICMS-ST tradicional, específico de alguns convênios estaduais — não foi encontrada definição
  explícita no código lido; recomenda-se validação com o time fiscal.
- **Cliente contribuinte vs não contribuinte:** a regra depende de `IsContribuinte(scadger->rpessoa,
  scadger->rinsc, scadger->rme)` (`ganlib5.prg:33198,33217`). **Este é o mesmo `IsContribuinte` já
  identificado em [00-cadastros-indice.md](00-cadastros-indice.md) como tendo um marcador de conflito de
  merge (CVS) não resolvido em `ganlib4.prg:72469-72473`** — ou seja, **a própria decisão de aplicar ou
  não ICMS-ST/Partilha em uma venda pode estar sendo tomada com base em uma função cuja lógica de negócio
  real (qual dos dois ramos do merge está ativo em produção) não está clara no código-fonte lido.** Esse
  ponto deve ser resolvido com o time de negócio **antes** de portar qualquer regra de ICMS-ST/DIFAL.
- **Operação interna vs interestadual:** para transferências interestaduais a partir do CD de Cajamar/CDs
  equivalentes, a aplicabilidade do ST depende adicionalmente de existir **convênio/protocolo de ICMS-ST
  vigente entre as UFs envolvidas** e de o produto **não** estar cadastrado como exceção nesse
  convênio/protocolo, e de o NCM do produto estar dentro do escopo do convênio — implementado em
  `Apl_ST_Transf_Interest` (`libregime.prg:7553-7654`), que consulta as tabelas `TABCONVPROTICMSST`,
  `TABPRONAOAPLIC` e `TABNCM`.
- **Produto imune de ICMS:** zera a aplicação de ST (`ganlib1.prg:60207-60211`, `EhProdutoImuneICMS`, ver
  seção 9).

### 3.2 Cálculo da MVA (Margem de Valor Agregado) e "MVA ajustada"

Implementado em `calc_item_icmsst()` (`ganlib4.prg:53691-54005`), a função central de cálculo de ICMS-ST
usada tanto para item de saída (chamada a partir de `ganlib1.prg:60232` e `:60287`) quanto — com outro
significado de parâmetros — para itens de entrada/transferência entre CDs (`MedMov_Entrada_Transf_Cajamar`,
`libregime.prg:7768`). **Atenção:** os nomes de parâmetro da função (`cCodFor`, `cUFEntrada`) sugerem
desenho original para ENTRADA (compra); no fluxo de saída, a filial emitente é passada no lugar do
"fornecedor" (`GetFilialScadGer(ffir)`, `ganlib1.prg:60232`) — **[INFERÊNCIA]** reaproveitamento de uma
mesma rotina para os dois sentidos, comum neste código, mas que aumenta o risco de um efeito colateral não
intencional ao alterar a função para um dos dois usos.

**Caso operação interna (mesma UF origem/destino):**
```
nMarg_St := ficm_exc->emarg                    // MVA "crua" cadastrada

// Ajuste regional (filial 2F/CD ES, ou regra "exc_icms_ent(8,...)"):
se filial == "2F" OU regra de exceção tipo 8 aplicável:
    nMarg_St := ROUND( ( (1+emarg/100) * (1-aliq_ICMS_entrada/100) / (1 - MAX(esubtrib,eicm)/100) - 1 ) * 100 , 2 )
```
Fonte: `ganlib4.prg:53801-53817`.

**Caso operação interestadual — "MVA ajustada" (fórmula do Convênio ICMS 35/2011, cláusula segunda):**
```
nAliqICMSCalculada := esubtrib * fatorBC          // (ou esubtrib puro, se houver exceção "regra 5")

se aliquota_ICMS_original < nAliqICMSCalculada  E  não há exceção "regra 6":
    nMarg_St := ROUND( ( (1+emarg/100) * (1 - aliq_ICMS_original/100) / (1 - nAliqICMSCalculada/100) - 1 ) * 100 , 2 )
senão:
    nMarg_St := ficm_exc->emarg                    // MVA original, sem ajuste
```
Fonte: `ganlib4.prg:53819-53861` (com variações adicionais para "Glosa" — regra 4 — e regra 5, que somam
outra rodada de ajuste). Esta é a fórmula padrão nacional de **"MVA ajustada"**:
`MVA ajustada = [(1+MVA original) × (1−Alíq.interestadual) / (1−Alíq.interna destino)] − 1`.

**Fórmula inversa (destacar o ICMS-ST embutido em um valor de mercadoria já com ST)** — usada por
`ReverteICMSST(cFil_Origem, cFil_Destino, cProduto, nVlrMerc)` (`libregime.prg:7451-7484`), relevante para
entender o "fator ICMS-ST" que soma tudo (produto + MVA + diferencial de alíquota) em um único
multiplicador:
```
nFatorICMSST := ( ( (1+nMarg_St/100) * aliq_ST − aliq_ICMS_normal ) / 100 ) + 1
nVlrMerc_sem_ST := nVlrMerc / nFatorICMSST
```
Fonte: `libregime.prg:7480-7481`.

### 3.3 Base de cálculo e valor do ICMS-ST

```
nValorMVA        := (valor_produto + valor_IPI + valor_frete) * nMarg_St / 100
nBaseCalcICMSST  := nValorMVA + valor_produto + valor_IPI + valor_frete

// ICMS "normal" (operação própria) recalculado dentro desta mesma função para servir de dedução:
nBaseICMSNormal  := valor_produto + valor_frete
nValorICMS       := nBaseICMSNormal * aliq_ICMS / 100

se operação interestadual:
    aliq_ICMSST_reduzida := aliq_ST * fatorBC
    // ajuste RJ: abate 1% referente ao Fundo de Combate à Pobreza embutido na alíquota de destino,
    // salvo regra de exceção específica por fornecedor/UF (tabela EICMS_EXC_FECP)
    se UF_entrada == "RJ": aliq_ICMSST_reduzida -= FICM_EXC->EFECP  (condicionalmente)
    se aliq_ICMSST_reduzida < aliq_ICMS  E  regra de exceção "7" aplicável:
        nValorICMS := nBaseICMSNormal * aliq_ICMSST_reduzida / 100
    senão:
        nValorICMS := nBaseICMSNormal * aliq_ICMS / 100

nICMS_ST := ( nBaseCalcICMSST * ( (aliq_ST + FCP_se_tipo_N) * fatorBC ) / 100 ) − nValorICMS
se nICMS_ST < 0 → nICMS_ST := 0                       // trava em zero, nunca negativo

// Ajuste final: a base de cálculo do ST também sofre a mesma redução percentual (fatorBC)
nBaseCalcICMSST := nBaseCalcICMSST * fatorBC
```
Fonte: `ganlib4.prg:53865-53991`. Fórmula equivalente à regra nacional padrão:
`ICMS-ST = [(Base própria + IPI + Frete) × (1+MVA) × Alíquota interna destino] − ICMS da operação própria`,
com a peculiaridade de que **o fator de redução de base (`fatorBC`) é aplicado tanto na alíquota do ST
quanto, de novo, sobre a base final do ST** — isto é intencional no código (comentário
`ganlib4.prg:53976-53980`, "Ajuste da redução da base de cálculo do ICMS ST em operações dentro do
estado"), mas é um ponto de **múltipla aplicação do mesmo percentual de redução que merece dupla-checagem
aritmética** por quem for portar a fórmula.

**Produto imune:** zera tudo (`ICMS_ST := 0`, todos os campos do array de retorno) quando
`EhProdutoImuneICMS("S", UF, produto)` é verdadeiro (`ganlib4.prg:53994-53999`).

### 3.4 FCP-ST (Fundo de Combate à Pobreza sobre a Substituição Tributária)

O valor de FCP-ST é somado à alíquota de ICMS-ST antes de multiplicar pela base, quando `ficm_exc->etp_fecp
== "N"` (tipo de FECP "não embutido" na alíquota de ST cadastrada) — `ganlib4.prg:53968,53984,53990`.
**[INFERÊNCIA]** O campo `ETP_FECP` parece distinguir se o FCP já está embutido na alíquota `esubtrib`
cadastrada (`"I"` = incluído) ou deve ser somado à parte (`"N"` = não incluído); não foi encontrada
documentação textual da tabela `FICM_EXC` que confirme os dois valores possíveis do campo com 100% de
certeza.

---

## 4. DIFAL / Partilha do ICMS — Vendas Interestaduais para Não Contribuinte (EC 87/2015)

### 4.1 Quando se aplica

Determinado por `EhPartilha(cMov, lBuscaEnderecoPed, cCodigoCliente, cFilialOrigem, lEmissaoManual,
nCidade)` — versão de produção em `ganlib4.prg:63756-63840` (existe uma versão simplificada e mais antiga,
`My_GravaPartilhaDetalhe`/`My_CalcICMSPartilha`, usada apenas pela rotina de correção em lote
`duas_calc_icmspro.prg`, ver seção 4.4). Todas as condições abaixo devem ser verdadeiras:

1. Data atual ≥ `_TAGXMLPARTILHA` (parâmetro de regua — data de entrada em vigor da tag de partilha no
   XML da NFe).
2. **UF de origem ≠ UF de destino** (operação interestadual).
3. **Cliente não é contribuinte de ICMS**: `cPessoa == "F"` (pessoa física) **OU**
   `!IsContribuinte(pessoa, inscrição_estadual, rme)` — **mesma função com risco de merge conflict
   descrito na seção 3.1**.
4. O **tipo de movimento** (`cTipoMov`) está nas réguas `_MOV_CALC_PARTILHA` ou `_MOV_CALC2_PARTILHA`
   (listas parametrizáveis de tipos de documento).
5. A filial/pedido **não** está sob a regra `NFe_V400EhRetira` (venda com retirada em loja por filial em
   versão 4.00 da NFe — nesse caso não há partilha, provavelmente por não ser considerada operação
   interestadual "remota").

Fonte: `ganlib4.prg:63830-63836`.

### 4.2 Fórmula de cálculo (versão de produção — `CalcICMSPartilha`, `ganlib6.prg:8591-8722`)

```
// 1. Alíquotas
percFCP          := GetPercFCP_UF(UF_destino, produto)          // ver 4.3
aliqICMS_destino := aicm(<branco>, UF_destino, UF_destino) − (percFCP, se tipo_conta=="D")
percPartilha     := GetPercPartilhaICMS()                        // ver 4.3 (calendário EC 87/2015)
aliqICMS_inter   := aicm(produto, UF_origem, UF_destino)          // alíquota interestadual

// 2. Exceção cadastrada na UF de destino (FICM_EXC) — pode reduzir a base e/ou sobrepor a alíquota
se existe FICM_EXC(produto, UF_destino):
    se há convênio/protocolo específico entre UF_origem e UF_destino para o produto:
        fatorReducaoBase := conforme FICM_EXC->EBC (mesma regra 100/EBC da seção 2.2)
    aliqICMS_destino := (ESUBTRIB, se >0, senão EICM) − (percFCP, se tipo_conta=="D")

// 3. Base de cálculo e ICMS no destino
baseCalculo      := (valor_produto + valor_frete) * fatorReducaoBase
valorICMS_destino:= baseCalculo * aliqICMS_destino / 100

// 4. ICMS da operação própria (se não informado como parâmetro)
baseCalculoOP    := (valor_produto + valor_frete) * fatorReducaoBase_origem   // via abc_icm
valorICMS_OP     := baseCalculoOP * aliqICMS_inter / 100

// 5. Diferencial de alíquotas (DIFAL) e partilha
valorDifal       := MAX(0, valorICMS_destino − valorICMS_OP)
valorICMS_UF_Destino := valorDifal * percPartilha / 100
se ano_da_NF >= 2019:
    valorICMS_UF_Remetente := 0                       // desde 2019, 100% vai para o destino
senão:
    valorICMS_UF_Remetente := valorDifal − valorICMS_UF_Destino

// 6. FCP do destino
valorFCP_UF_Destino := baseCalculo * percFCP / 100

// Ajuste específico Bahia: se há FCP e a base ficou zerada (tipo de movimento "_MOV_CALC2_PARTILHA"),
// a Bahia exige que o FCP seja calculado mesmo assim, sobre produto+frete brutos:
se UF_origem == "BA" e percFCP>0 e baseCalculo==0:
    valorFCP_UF_Destino := (valor_produto + valor_frete) * percFCP / 100
```
Fonte: `ganlib6.prg:8616-8721`. Todos os valores finais passam por `MyRound(...,2)` — **ver seção 11 sobre
o comportamento de truncamento, não arredondamento, desta função** — exceto `vICMSUFDest`, que desde a
correção `PR34375` (rejeição SEFAZ por divergência de valor) passou a usar `Round()` padrão em vez de
`MyRound()` (`ganlib6.prg:8690-8691`, comentário: *"REJEICAO Valor do ICMS Interestadual para UF de Destino
difere"*) — **inconsistência confirmada entre os dois métodos de arredondamento dentro da mesma função**,
resultado de uma correção pontual de bug de rejeição de NFe.

Zeragens adicionais observadas: produto imune de ICMS (`EhProdutoImuneICMS`) zera tudo
(`ganlib6.prg:8694-8703`); UF de destino cadastrada em `EXCLUSAO_PARTILHA` com `LANCAMARGEM='S'` zera
apenas os valores de ICMS UF destino/remetente, mantendo o restante (`:8706-8709`); UF "FCP inelegível"
(`FCP_inelegivel_xml`) zera apenas o FCP (`:8713-8716`).

### 4.3 Percentuais regulatórios (calendário EC 87/2015)

`GetPercPartilhaICMS()` (`ganlib3.prg:73431-73446`) implementa o calendário de transição da partilha entre
UF de origem e destino definido pela EC 87/2015:

| Ano | % para a UF de destino |
|---|---|
| ≤ 2016 | 40% |
| 2017 | 60% |
| 2018 | 80% |
| ≥ 2019 | 100% |

`GetPercFCP_UF(cUF, cCodPro, cTipoConta)` (`ganlib3.prg:73336-73425`) obtém o percentual de FCP: primeiro
tenta um parâmetro de regua `_PERC_FCP_<UF>`; se zero, busca exceção cadastrada em `FICM_EXC` por
produto+UF; se ainda zero, busca por hierarquia de NCM (`_PFCP_<UF>_<NCM4>`, depois `NCM6`, `NCM7`, NCM
completo). Produtos com código iniciado em `"99"` (produtos "genéricos"/agrupados) **nunca** têm FCP
calculado por regra explícita (comentário: *"Portaria CAT 115 — Para produtos 99 não deverá retornar o
FECP"*, `ganlib3.prg:73354-73355`).

### 4.4 Variante legada usada em rotina de correção em lote (`duas_calc_icmspro.prg`)

`duas_calc_icmspro.prg` é um **utilitário de correção manual/lote** (menu interativo, roda sob demanda,
gera log CSV e envia e-mail — não é chamado durante a emissão normal de NF). Sua função
`My_CalcICMSPartilha` (linhas 342-390) usa uma **fórmula mais simples**, baseada em diferença de
**alíquotas** em vez de diferença de **valores em R$**:

```
diferencialAliquota := aliqICMS_UF_Destino − aliqICMS_Interestadual
valorDifal           := baseCalculo * diferencialAliquota / 100
```
em vez da versão de produção (`ganlib6.prg`), que calcula `valorICMS_destino − valorICMS_OP` em reais
(considerando eventuais reduções de base assimétricas entre origem e destino). **As duas fórmulas só
coincidem quando não há redução de base de cálculo diferente entre origem e destino** — em qualquer outro
caso, podem gerar resultados distintos. Como `duas_calc_icmspro.prg` é explicitamente uma ferramenta de
"correção de erro" apontada para notas rejeitadas pela SEFAZ (códigos de rejeição 663/693/697/798/799/800,
citados em `duas_calc_icmspro.prg:61-66`), **não deve ser usada como referência para a regra de cálculo
"correta"** — a fórmula de `ganlib6.prg:CalcICMSPartilha` é a que deve ser portada como cálculo
transacional principal. **[INFERÊNCIA]** é possível que `My_CalcICMSPartilha` seja uma versão mais antiga
do algoritmo, anterior ao refinamento feito em `RFS23292` (comentário "Revisar o cálculo da Partilha +
FECP — Revisão Geral da Regra de Cálculo"), mantida congelada dentro do utilitário de correção.

---

## 5. FCP (Fundo de Combate à Pobreza) — resumo

O FCP aparece em dois contextos distintos, com fórmulas diferentes:
- **FCP embutido no ICMS-ST** (operação interna) — ver seção 3.4: somado à alíquota de ST antes de aplicar
  sobre a base do ST, condicionado a `ETP_FECP == "N"`.
- **FCP da partilha interestadual (FCP UF destino)** — ver seção 4.2: `baseCalculo × percFCP / 100`,
  calculado separadamente do DIFAL propriamente dito, com ajuste específico para a Bahia.

Em ambos os casos, o percentual de FCP vem de `GetPercFCP_UF` (seção 4.3), com produtos "99" isentos por
regra de portaria.

---

## 6. PIS/COFINS

### 6.1 Alíquotas padrão e exceções

Alíquotas default do regime não-cumulativo: **PIS = 1,65%**, **COFINS = 7,6%** (`ganlib1.prg:2952`,
comentário `niCofins := 7.6` em `ganlib1.prg:2990` — variável inicializada com esse valor). **Não foi
encontrada, na leitura realizada, qualquer lógica de cálculo de PIS/COFINS pelo regime cumulativo (3%/0,65%)
nem por Simples Nacional** — reforça a leitura da seção 8 de que a Fast Shop opera no regime não-cumulativo
(Lucro Real).

Zeragem de alíquota (`aPIS`/`aConfins`/`aCofins`, `ganlib1.prg:2944-3041`) ocorre quando o produto (SKU)
está cadastrado em `FPIS_EXC` com `ppis = 0`, indicando um dos regimes especiais abaixo (determinados pela
função mais nova `CalculaPIS`, `ganlib4.prg:38311-38397`, ativada pelo parâmetro de regua `_QIF_PISCOFINS`):

| `cTipoExcecao` (tabela `PISCOFINS`, por NCM) | Efeito |
|---|---|
| `"M"` | **Monofásico** — alíquota zerada (tributação concentrada na indústria/importador) |
| `"S"` | **Substituição Tributária** de PIS/COFINS — alíquota zerada |
| `"B"` | **Matéria-Prima do Bem** (isenção específica, provavelmente Lei do Bem/insumos de informática) — alíquota zerada |

Fonte: `ganlib4.prg:38373-38385`. Produtos do tipo `mprod == 'CA00'` (categoria "Car Audio"
**[INFERÊNCIA]**, por analogia ao uso do literal `"CA"` em outros pontos do código) também têm regra de
zeragem à parte (`ganlib1.prg:3013-3038`).

### 6.2 Base de cálculo padrão

Por padrão, a base de cálculo de PIS e de COFINS por item é:
```
base_PIS = base_COFINS = round( (preço_unitário × quantidade) + frete_item + despesas_serviço , 2 )
valor_PIS    = round( base_PIS    × aliq_PIS    / 100 , 2 )
valor_COFINS = round( base_COFINS × aliq_COFINS / 100 , 2 )
```
Fonte: `ganlib1.prg:15007-15015` (e repetido em `:17130-17133`, `:60757-60758`, `:61719-61720`). Este
continua sendo o comportamento default (regra `'0'`, ver 6.3).

### 6.3 Exclusão do ICMS da base de PIS/COFINS ("tese do século" — RE 574.706/STF) e regras vigentes por data

Demanda **DMND0001347** ("EXCLUSAO ICMS NA BC PIS E COFINS - SAIDAS", implementada 17/01/2024, últimas
alterações citadas até 31/03/2026) introduziu um mecanismo de **regra vigente por data**, controlado pela
tabela `VIGENCIA_R_SAI_EXC_ICMS` e consultado por `fRegra_Vigente_Atual_Sai()` (`ganlib5.prg:57661-57683`).
Três regras coexistem no código, escolhidas por vigência (não há eliminação de código antigo — a regra
ativa é decidida em runtime por uma tabela de datas):

- **Regra `"0"` — comportamento legado**: `base_PIS_COFINS = nTOTAL_ITEM` (valor total do item, sem
  qualquer exclusão de ICMS) — `ganlib5.prg:57905-57906`.
- **Regra `"1"` — exclui ICMS próprio e DIFAL/Partilha:**
  ```
  base = vProd + vFrete + vOutro − vICMS_proprio − vICMS_UFDestino(DIFAL) − vFCP_UFDestino
  ```
  `ganlib5.prg:57901-57903`.
- **Regra `"2"` — exclui ICMS próprio + DIFAL + ICMS efetivo/retido (mais abrangente):**
  ```
  se há ICMS "efetivo" (Convênio ICMS 52, substituição tributária com carga efetiva declarada):
      base = vProd + vFrete + vOutro − vICMS_proprio − vICMS_UFDestino − vICMS_Efetivo − vFCP_UFDestino
  senão:
      base = vProd + vFrete + vOutro − vICMS_proprio − vICMS_UFDestino − (vICMS_Substituto + vICMS_ST_Retido) − vFCP_UFDestino
  ```
  `ganlib5.prg:57892-57899`.

Onde, para as regras `1` e `2` (bloco comum `cCOD_REGRA $ '12'`, `ganlib5.prg:57745-57809`):
- `vProd` = quantidade × valor unitário sem encargos (`Valorsemencargos`), com tratamento especial para
  IPI de "importação sob encomenda" (deduz o IPI unitário importado do preço antes de multiplicar pela
  quantidade, em certas condições de tipo de documento).
- `vOutro` inclui encargos + despesas de serviço do item, **mais o ICMS-ST do item** (`rsc_icmst`) — exceto
  quando o tipo de documento é `TZ`/`WA` ou é uma transferência com ST aplicável por `Calc_ST_Trans`, ou
  quando é revenda/CD Paraíba com cliente contribuinte, ou filial `2G` com tipos `TS`/`TD`/`TQ` — mais o
  valor do IPI (exceto para NFe versão 4.00, onde o IPI é subtraído em vez de somado — `ganlib5.prg:57772-57779`).
- O **FCP do destino só entra na base** (dedução) quando a operação é elegível a Partilha
  (`EhPartilha`) e o produto não é imune de ICMS, e ainda depende de `FCP_inelegivel_xml` para a UF.

**Risco de compliance:** a data de corte exata para cada regra está em uma tabela de banco
(`VIGENCIA_R_SAI_EXC_ICMS`), não no código-fonte — **portanto este documento não pode afirmar, sem consultar
o banco Oracle de produção, qual regra estava/está vigente em qual período.** Isso é essencial para
reprocessamento retroativo de qualquer nota fiscal histórica. **Recomenda-se extrair o conteúdo real dessa
tabela (e de `MOV_SAI_EXC_ICMS`, que define quais tipos de movimento entram nesta lógica via
`Tipo_Movimento_DMND0001347`, `ganlib5.prg:57614-57636`) antes de fixar qualquer regra no sistema novo.**

### 6.4 Alíquotas diferenciadas por NCM/UF (imunidade, alíquota zero, alíquota diferenciada)

`Aliquota_Diferenciada_Piscofins(cCODPROD, cUFDEST, dDATA)` (`ganlib5.prg:57934-57973`) consulta a tabela
`FICM_DTGRP` por UF+código de exceção (derivado do produto) e pode indicar: `IMUNE_PISC='S'` (imune),
`AZERO_PISC='S'` (alíquota zero) ou `ADIF_PISC='S'` (alíquota diferenciada, com `ALIQ_PIS`/`ALIQ_COF`
próprios). **[INFERÊNCIA]** não foi possível, dentro do escopo desta leitura, encontrar o ponto exato onde
esta função é chamada dentro do fluxo principal de gravação de `FRSCOMP` (pode ser consumida apenas pela
geração do XML da NFe em `ganlib3.prg`, fora do escopo lido) — recomenda-se busca adicional antes de
assumir que ela sempre substitui as alíquotas de 6.1/6.2.

---

## 7. IPI

Cálculo simples observado (sem substituição tributária de IPI neste domínio de saída ao consumidor):
```
base_IPI  := round( (valor_produto × quantidade) + frete_item + despesas_serviço , 2 )
valor_IPI := round( base_IPI × aliquota_IPI / 100 , 2 )
```
Fonte: `ganlib1.prg:60214-60223` e `:61638-61644`. A alíquota de IPI sofre um ajuste de "tamanho de tipo de
produto" para famílias `AF00`/`IL00` (**[INFERÊNCIA]** provavelmente embalagens/produtos vendidos por
fração, ex. eletros grandes divididos em múltiplos volumes): a alíquota informada é dividida por
`2.298851` antes de aplicar (`ganlib1.prg:60005`, `ganlib4.prg:53782`) — constante mágica sem explicação no
código; **precisa confirmação do time fiscal/cadastro de produto sobre a origem exata desse fator.**

---

## 8. Regime Tributário do Emitente e do Destinatário

### 8.1 Emitente (Fast Shop) — Regime Normal (Lucro Real/Presumido), não Simples Nacional

O campo `CRT` (Código de Regime Tributário) do emitente, que compõe o XML da NFe, é **fixado em "3"**
("Regime Normal") diretamente no código, sem qualquer lógica condicional:
```
hNfe_Emitente:CRT_EMITENTE := "3"  // Fixo
```
Fonte: `ganlib3.prg:21542`, consumido na tag `<CRT>` do XML em `ganlib3.prg:25289`. Confirma que a Fast
Shop **não opera pelo Simples Nacional** (CRT 1/2) em nenhuma de suas emissões de NF de saída modeladas
neste código — é consistente com as alíquotas padrão de PIS/COFINS não-cumulativo (1,65%/7,6%) descritas na
seção 6.1, que só se aplicam a Lucro Real. **Nota importante para quem reimplementar:** como este valor é
uma constante fixa no código-fonte, **não existe hoje nenhuma lógica de "regime tributário do
emitente" a portar** além do próprio valor fixo "3" — qualquer necessidade futura de suportar múltiplos
regimes (ex. uma filial/CNPJ sob Simples Nacional) exigiria desenho novo, não presente no legado.

Não há, portanto, **[INFERÊNCIA]**, "libregime.prg" apesar do nome não trata do regime tributário
corporativo (Simples/Lucro Real/Presumido) — é um módulo de regras logísticas/fiscais específicas do
**"Regime Especial" de transferência entre Centros de Distribuição** (Cajamar I/II/III, Extrema-MG,
Espírito Santo, Paraíba), um mecanismo de diferimento/suspensão de ICMS em transferências internas
homologado junto à SEFAZ-SP para a operação logística da Fast Shop, não um regime de tributação de pessoa
jurídica (`libregime.prg:1-27`, comentários "CD Cajamar II - Filial de Venda", "Data do Go Live! do Projeto
Regime Especial"). O uso do termo "regime" nesse arquivo é 100% sobre esse programa logístico-fiscal, e não
deve ser confundido com CRT/Simples Nacional.

### 8.2 Destinatário/cliente — contribuinte vs não contribuinte

O sistema não modela "regime tributário do cliente" como Simples/Lucro Real, mas sim a dicotomia
**contribuinte de ICMS vs não contribuinte** (pessoa física, ou pessoa jurídica sem inscrição estadual
ativa/isenta), via `IsContribuinte(rpessoa, rinsc, rme)`. Essa classificação é o gatilho central que decide:
ICMS-ST se aplica de forma diferente (seção 3.1), se há DIFAL/Partilha (seção 4.1). **Como já registrado em
[00-cadastros-indice.md](00-cadastros-indice.md), esta função tem um marcador de merge não resolvido
(`ganlib4.prg:72469-72473`) — validar em produção qual ramo está ativo antes de portar qualquer regra que
dependa dela.**

Referências a "Simples Nacional" encontradas no código de saída são todas sobre **fornecedores de compra**
(bloqueio de fornecedor Simples Nacional para abastecer o CD Paraíba, `libregime.prg:5454`) ou sobre
**validações de NF de terceiros recebidas** (alerta de CFOP incorreto em NF de venda **recebida** de
terceiro emitida por optante do Simples, `ganlib1.prg:1117-1122,75603-75608`) — nenhuma delas altera o
cálculo de imposto da própria NF de saída da Fast Shop.

---

## 9. Isenções, Imunidades e Reduções de Base de Cálculo

### 9.1 Produto "imune de ICMS"

`EhProdutoImuneICMS(cTipoOper, cUF, cProduto, cNCM, cFornecedor, dDataBase, nAliqIcm, cCst, cTxtPortaria)`
(`ganlib5.prg:40445+`) consulta uma hierarquia de tabelas de exceção (`EICMS_EXC_IMUNE`), casando por
**produto+UF**, depois **NCM completo+UF**, depois **NCM(7)+UF**, depois **NCM(4)+UF**, depois
**fornecedor+UF**, filtrando por vigência (`DTVIGINI`/`DTVIGFIM`). Quando encontrado, força a alíquota de
ICMS efetiva, o CST permitido (`cstperm`) e marca o produto como imune — impactando diretamente `abc_icm`
(zera o fator de base, seção 2.2), `calc_item_icmsst` (zera ICMS-ST, seção 3.3) e `CalcICMSPartilha` (zera
Partilha/DIFAL, seção 4.2). **[INFERÊNCIA]** É provável que trate de imunidade constitucional (ex. livros,
jornais, papel — art. 150 VI CF/88) ou de produtos com isenção/não-incidência específica cadastrada por
convênio, mas o código lido não documenta textualmente o alcance jurídico exato — validar com o time
fiscal antes de generalizar a regra.

### 9.2 Redução/ampliação de base via portaria (`FICM_EXC->EBC`)

Já descrito na seção 2.2 (`abc_icm`). O sistema também monta uma **mensagem textual explicativa** para o
usuário/relatório fiscal a cada vez que uma redução por portaria é aplicada (ex.: *"Redução B.Calc.item 3
para 41.18% cf. Portaria..."*, `ganlib1.prg:60139-60168`), o que indica que reduções de base regionais
(convênios/portarias estaduais específicas) são **comuns e correntes** no fluxo de venda, não uma exceção
rara.

### 9.3 ICMS desonerado (`icms_deson`)

Quando há benefício fiscal cadastrado (`rscodbenef`) e redução de base (`rsred_bc > 0` e `<> 100`), fora do
Rio de Janeiro, calcula-se o **valor do ICMS que teria sido cobrado sem o benefício**, para a tag
`vICMSDeson` do XML da NFe:
```
icms_deson := round( (quantidade × valor_unitário) × (aliquota_cheia/100) − valor_ICMS_efetivamente_cobrado , 2 )
```
Fonte: `ganlib1.prg:61559-61563`. Para o Rio de Janeiro há uma função dedicada,
`CalcDesoneracaoS(...)` (`ganlib1.prg:61537`), não lida em detalhe neste levantamento — **[INFERÊNCIA]**
provavelmente por regra estadual específica do RJ (FECP) que exige cálculo de desoneração diferente do
restante do país.

---

## 10. IBS/CBS — Reforma Tributária (EC 132/2023)

O sistema já contém implementação ativa e recente (comentários datados de novembro/2025 a março/2026) da
Reforma Tributária sobre o Consumo, centralizada em `lib_tax.prg`. **Esta é a área do código com maior
volume de mudanças muito recentes — deve ser tratada como "em desenvolvimento ativo", não como regra
estabilizada.**

### 10.1 `CalcTaxNew` — motor de cálculo de IBS/CBS (`lib_tax.prg:31-202`)

Fluxo, por tipo de movimento (`cCodMov`), usando a tabela `ECADMOV` (campo `ID_GRUPO`) e a tabela
`GRUPOS_TIPOMOV` para descobrir o **grupo de tributação** do movimento:

1. Se o movimento não está parametrizado com um grupo → retorna hash vazio (sem IBS/CBS calculado).
2. Se a **regra do grupo é "ORIGEM"** (`hGrupoMov["REGRA"] == "ORIGEM"`) → os valores são **copiados da NF
   de origem referenciada** (`GetTaxNF`, útil para devoluções — os impostos da devolução replicam os da
   venda original, proporcional à quantidade devolvida via regra de três simples sobre cada
   alíquota/valor: `valor_devolvido = valor_original / qtde_original × qtde_devolvida`,
   `lib_tax.prg:262-282`).
3. Caso contrário, se a **regra é "EXCEÇÃO"** (`REGRA == "EXCECAO"`), busca uma parametrização específica
   por produto+UF em `EXCECAO_CBS_IBS_UF` via `EFHPROD->HGRPEXCIBS` (`TaxGrupoExcecao`,
   `lib_tax.prg:2391-2421`), que pode sobrepor CST, classificação tributária e alíquotas de IBS-UF,
   IBS-MUN e CBS.
4. Para cada tributo (**IBS-UF**, **IBS-MUN**, **CBS**), se a alíquota do grupo for `"PADRÃO"`, busca a
   alíquota padrão vigente por tabela (`ALIQ_IBSUF`, `ALIQ_IBSMUN`, `ALIQ_CBSPADRAO`, todas filtradas por
   vigência `SYSDATE BETWEEN VIG_INI AND VIG_FIM`); se for `"SEM ALIQ"`, zera a base de cálculo inteira
   (para não gerar a tag `<gIBSCBS>` no XML); senão, usa o valor numérico informado diretamente no grupo.
5. Aplica **redução percentual por classificação tributária** (`CAD_CLAS_TRIB`, campos
   `PercRedCBS`/`PercRedIBSUF`/`PercRedIBSMUN`):
   ```
   aliquota_efetiva = aliquota_padrao − (aliquota_padrao × percentual_reducao / 100)
   valor_tributo     = round( base_calculo × aliquota_efetiva / 100 , 2 )
   ```
   Fonte: `lib_tax.prg:152-197`.

**Alíquotas default "de segurança"** (usadas se a tabela de alíquotas vigentes não retornar nada):
IBS-UF = **0,1%** (`lib_tax.prg:453`), CBS = **0,9%** (`lib_tax.prg:501`). **[INFERÊNCIA]** parecem ser
valores de teste/homologação da fase de transição inicial (2026) da reforma, não alíquotas definitivas —
não devem ser tratados como regra de negócio permanente sem confirmação.

### 10.2 Base de cálculo consolidada IBS/CBS (`IBS_CBS_BaseCalc`, `lib_tax.prg:2282-2357`)

Para NF de **saída** (fora do fluxo de entrada):
```
base = vProd(RSQTE × valor_sem_encargos) + vFrete(RSVRFRETE)
     + vOutro(RSVR_IPI + encargos + RSDESPSRV + RSC_ICMST(ICMS-ST) + VRDIFAL + FCP_DIFAL + VRST_RV)
     − vPIS(RSVR_PIS) − vCOFINS(RSVR_COF)
     − vICMS(RSVR_ICMS + RSVR_ICMSF) − vICMSUFDest(P_VICMSUFD) − vFCP(VFCP) − vFCPUFDest(P_VFCPUFDE)
resultado = round(base, 2)
```
Fonte: `lib_tax.prg:2329-2357`. Ou seja, o IBS/CBS é calculado sobre um valor que **já exclui ICMS, DIFAL,
FCP, PIS e COFINS** — mecânica de "imposto por fora" coerente com o desenho da reforma (tributos não devem
compor a base uns dos outros na fase de transição).

### 10.3 Serviços (NFSe) — `CalcTaxServ` (`lib_tax.prg:515-594`)

Fórmula análoga para serviços, usando a tabela `ALIQ_ISS` (join com `SCADCID` por código IBGE) e campos de
**alíquota regulatória/de transição** (`ALQ_TRIBREG`), **diferimento** (`ALQ_DIFERIM`) e **crédito
presumido** (`ALIQ_CREDPRE`, exclusivo de IBS) — sugerindo que o sistema já modela o **período de
transição escalonado** previsto na EC 132/2023 (2026-2032), com múltiplas variantes de alíquota coexistindo
por item.

### 10.4 O que ainda não parece implementado / precisa confirmação

- Não foi localizada, no escopo lido, uma rotina de **Imposto Seletivo** ("imposto do pecado") previsto na
  reforma — apenas menções de campo em nomes de hash (`hIBSCBS`) sem lógica de cálculo associada.
  **[INFERÊNCIA]** pode estar fora do escopo de produto da Fast Shop (bens não sujeitos ao Imposto
  Seletivo) ou simplesmente não ter sido lido nesta amostragem.
- A convivência **IBS/CBS vs ICMS/PIS/COFINS "tradicionais"** durante o período de transição (2026-2032,
  com redução progressiva das alíquotas antigas) não foi encontrada como uma régua de "percentual de
  convivência" nas rotinas lidas — os campos `PBVF_*`/`REPB_*`/`RSAN_*` do data-model (ver
  [01-fiscal-saida.md](../data-model/01-fiscal-saida.md)) sugerem que existe alguma lógica de transição
  por UF, mas ela não foi localizada dentro do escopo desta leitura (provavelmente em rotinas de geração
  do XML da NFe em `ganlib3.prg`, fora do escopo definido para esta análise). **Recomenda-se investigação
  dedicada antes de reimplementar qualquer cálculo de transição.**

---

## 11. Arredondamento — Regra Crítica para Compliance

Existem **pelo menos três comportamentos de arredondamento distintos** convivendo no mesmo domínio de
cálculo fiscal, e a escolha de qual é usado em cada fórmula **não é uniforme**:

1. **`Round(nValor, nCasas)`** — função nativa do Harbour, arredondamento matemático padrão (round-half).
   Usada em boa parte do código (`ganlib6.prg:8691`, diversas chamadas em `ganlib1.prg`).
2. **`MyRound(nValorCut, nCasasDec)`** (`ganlib1.prg:42152-42157`) — **não é um arredondamento matemático,
   é um TRUNCAMENTO**:
   ```
   função MyRound(valor, casas):
       texto := formata(valor, "999999999999999,9999999999")   // TRANSFORM com 10 casas decimais
       parte_inteira := texto antes da vírgula
       parte_decimal := primeiras <casas> posições do texto depois da vírgula (sem arredondar)
       retorna parte_inteira + "." + parte_decimal   convertido para número
   ```
   Ou seja, `MyRound(1.239, 2)` devolve **1.23** (trunca), não 1.24 como faria um `Round` padrão. Esta é a
   função usada na **maior parte dos cálculos de ICMS e ICMS-ST** deste documento (`nVrICMS :=
   MyRound(...)` em `duas_calc_icmspro.prg:126-127`; praticamente todo o bloco de `calc_item_icmsst` e do
   cálculo principal de ICMS em `ganlib1.prg`).
3. **`Round_Tx(nValor)`** (`ganlib3.prg:34291-34299`) — arredondamento matemático para 2 casas, seguido de
   **truncamento adicional para baixo se a parte fracionária for ≤ 0,02** (regra de negócio do
   departamento fiscal, ver seção 2.1) — usado apenas para a **alíquota efetiva** em cenários de
   redução/ampliação de base.

**Por que isso importa para a reescrita em Java:** se o sistema novo usar `BigDecimal.setScale(2,
RoundingMode.HALF_UP)` (comportamento intuitivo/"óbvio") em pontos onde o legado usa `MyRound` (truncamento
= `RoundingMode.DOWN`), os valores de centavos podem divergir da base fiscal histórica gravada em
`FRSCOMP`/`FRSAID`, gerando diferenças que, embora pequenas por item, se acumulam e podem gerar
**divergência de somatórios entre o XML da NFe autorizado (calculado pelo legado) e o recálculo feito pelo
sistema novo em auditorias/reprocessamentos**. Foi inclusive documentado um caso real de rejeição de NFe na
SEFAZ por essa exata causa (`ganlib6.prg:8690-8691`, comentário citando o erro `PR34375`). **Recomendação:
replicar exatamente `MyRound` como truncamento (`RoundingMode.DOWN`) em todo ponto onde o legado o usa, e
usar arredondamento padrão apenas onde o legado usa `Round`/`ROUND()` nativo — não normalizar os dois
comportamentos em um só sem validação explícita linha a linha com o time fiscal.**

---

## 12. `cor_media.prg` / `cor_media2016.prg` — Fora de Escopo (confirmado)

Ambos os arquivos foram lidos por completo. **Não têm relação com cálculo de imposto** — são utilitários
de correção manual do **custo médio móvel de estoque** (`RSMEDMOVEL` em `FRSCOMP`, `REMEDMOVEL` em
`ERECOMP`, `MVAL`/`MQTE` em `EMOVIMTO`), sincronizando o valor gravado no GAN com um arquivo externo
fornecido pela área contábil (`cor_media.prg:2-3`) ou por uma tabela de médias mensais de 2016
(`cor_media2016.prg:2-3`). **Ambas as rotinas estão desabilitadas em produção**: o próprio código executa,
logo no início, `LOGTxt(..., "rotina desabilitada")` seguido de `MyAlert("ROTINA DESABILITADA")` e `QUIT`
antes de abrir qualquer tabela ou pedir qualquer parâmetro (`cor_media.prg:25-27`,
`cor_media2016.prg:21-23`) — são **código morto ativo** (presente e compilável, mas com saída
incondicional no topo da função). Custo médio móvel é uma métrica de **custo de estoque**, não uma base de
cálculo de ICMS/PIS/COFINS/ICMS-ST de venda (que usam o **preço de venda**, `RSUNIT`, não o custo) —
confirmando que não pertence a este domínio.

---

## 13. Riscos e Pontos que Exigem Validação Contábil/Tributária Antes da Reimplementação

Resumo consolidado dos pontos já sinalizados **[INFERÊNCIA]** ou como risco ao longo do documento,
priorizados:

1. 🔴 **`IsContribuinte` tem um merge conflict não resolvido** (`ganlib4.prg:72469-72473`, já reportado em
   [00-cadastros-indice.md](00-cadastros-indice.md)) e essa função **decide diretamente** se ICMS-ST e
   DIFAL/Partilha se aplicam a uma venda interestadual (seções 3.1, 4.1, 8.2). É o achado de maior risco
   fiscal deste levantamento — precisa ser resolvido com o time de negócio/DBA (consultando qual ramo do
   merge está de fato compilado em produção) antes de portar qualquer lógica de ICMS-ST/Partilha.
2. 🔴 **Truncamento (`MyRound`) vs arredondamento matemático (`Round`) convivem sem padrão único** em
   fórmulas de ICMS/ICMS-ST/Partilha (seção 11) — risco concreto de rejeição de NFe/divergência de
   totais já documentado no próprio código-legado (`PR34375`).
3. 🟡 **Regras de exclusão do ICMS da base de PIS/COFINS mudam por data, armazenadas em tabela Oracle**
   (`VIGENCIA_R_SAI_EXC_ICMS`, `MOV_SAI_EXC_ICMS`) não lida nesta análise — sem o conteúdo real dessas
   tabelas não é possível afirmar com certeza qual fórmula (regra 0, 1 ou 2 da seção 6.3) vale para uma
   data histórica específica.
4. 🟡 **Reforma Tributária (IBS/CBS) está em desenvolvimento ativo** (mudanças de novembro/2025 a
   março/2026) — regras de transição/convivência com tributos antigos não foram totalmente localizadas
   (seção 10.4); alíquotas "default" (0,1% IBS-UF, 0,9% CBS) parecem placeholders de homologação.
5. 🟡 **Fator IPI "2.298851" para famílias de produto `AF00`/`IL00`** (seção 7) e **percentual `nRedAtivo`
   de redução de base para venda de ativo usado na filial Paraíba** (seção 2.3) são constantes/variáveis
   de regra de negócio sem explicação textual encontrada no código — confirmar origem regulatória exata.
6. 🟡 **Conceito de "carga líquida" (`TemCargaLiquida`/`ficm_exc->eclintra`)** que pode dispensar ICMS-ST
   (seção 3.1) não foi encontrado definido/documentado no código lido — confirmar com o time fiscal se é
   um regime de tributação concentrada alternativo reconhecido (comum em alguns convênios de
   combustíveis/bebidas) e suas regras completas.
7. 🟢 **`My_CalcICMSPartilha` (rotina de correção em lote) usa fórmula simplificada, divergente da fórmula
   de produção** (`CalcICMSPartilha` em `ganlib6.prg`) — não usar a versão do utilitário de correção como
   referência de regra "correta" (seção 4.4).
8. 🟢 `cor_media.prg`/`cor_media2016.prg` confirmados fora de escopo e desabilitados — nenhuma ação
   necessária além de não portá-los.

---

## Apêndice — Mapa de Funções-Fonte

| Função | Arquivo:linha | Papel |
|---|---|---|
| `my_aicm` | `duas_calc_icmspro.prg:403-585` | Alíquota de ICMS (produto+UF origem+UF destino), com exceções `FICM_EXC` |
| `aicm` / `abc_icm` | `ganlib1.prg:2815-2911` | Fator de redução/ampliação de base de cálculo do ICMS |
| `asubtrib` | `ganlib1.prg:2917-2941` | Produto tem ICMS-ST cadastrado para a UF? |
| `Round_Tx` | `ganlib3.prg:34291-34299` | Arredondamento de alíquota com regra "até 0,02 trunca" |
| `MyRound` | `ganlib1.prg:42152-42157` | Truncamento (não arredondamento!) para N casas decimais |
| `calc_item_icmsst` | `ganlib4.prg:53691-54005` | MVA, MVA ajustada, base e valor de ICMS-ST (item) |
| `calc_item_icmsst_guia` | `ganlib4.prg:45138+` | Variante para guia de recolhimento de ST (não detalhada) |
| `ReverteICMSST` | `libregime.prg:7451-7484` | Fórmula inversa: extrai ICMS-ST embutido em um valor |
| `Apl_ST_Transf_Interest` | `libregime.prg:7553-7654` | Aplicabilidade de ST em transferência interestadual (convênios) |
| `TemICMS_ST` | `ganlib5.prg:33181-33224` | Decide se o item tem ICMS-ST a calcular |
| `EhPartilha` | `ganlib4.prg:63756-63840` | Decide se a venda é elegível a DIFAL/Partilha (EC 87/2015) |
| `GravaPartilhaDetalhe` | `ganlib4.prg:63847+` | Orquestra e grava os campos de partilha no item |
| `CalcICMSPartilha` | `ganlib6.prg:8591-8722` | Fórmula de produção do DIFAL/Partilha + FCP destino |
| `GetPercFCP_UF` | `ganlib3.prg:73336-73425` | Percentual de FCP por UF/produto/NCM |
| `GetPercPartilhaICMS` | `ganlib3.prg:73431-73446` | Calendário de partilha EC 87/2015 (40/60/80/100%) |
| `My_CalcICMSPartilha` | `duas_calc_icmspro.prg:342-390` | Variante legada/simplificada, só usada em correção em lote |
| `aPIS` / `aConfins` / `aCofins` | `ganlib1.prg:2944-3041` | Alíquotas de PIS/COFINS, com zeragem por exceção |
| `CalculaPIS` | `ganlib4.prg:38311-38397` | Determina exceção monofásico/ST/MP do Bem por NCM |
| `Tipo_Movimento_DMND0001347` | `ganlib5.prg:57614-57636` | Tipo de movimento entra na exclusão de ICMS da base PIS/COFINS? |
| `fRegra_Vigente_Atual_Sai` | `ganlib5.prg:57661-57683` | Qual regra (0/1/2) de exclusão de ICMS está vigente hoje |
| `Calculo_Base_Pis_Cofins_Sai` | `ganlib5.prg:57687-57922` | Base de cálculo de PIS/COFINS por regra vigente |
| `Aliquota_Diferenciada_Piscofins` | `ganlib5.prg:57934-57973` | Alíquota/imunidade diferenciada de PIS/COFINS por NCM+UF |
| `EhProdutoImuneICMS` | `ganlib5.prg:40445+` | Produto imune de ICMS (por produto/NCM/fornecedor/UF) |
| `CalcTaxNew` | `lib_tax.prg:31-202` | Motor de cálculo IBS/CBS (Reforma Tributária) |
| `GetTaxNF` | `lib_tax.prg:209-286` | Réplica proporcional de IBS/CBS de NF de origem (devolução) |
| `IBS_CBS_BaseCalc` | `lib_tax.prg:2282-2357` | Base de cálculo consolidada de IBS/CBS |
| `CalcTaxServ` | `lib_tax.prg:515-594` | IBS/CBS para serviços (NFSe) |
| `TaxGrupoExcecao` | `lib_tax.prg:2391-2421` | Exceção de classificação/alíquota IBS/CBS por produto+UF |
| `IsContribuinte` | `ganlib4.prg:72469-72473` | 🔴 Cliente é contribuinte de ICMS? (merge conflict não resolvido) |
| `cor_media` / `cor_media2016` | `cor_media.prg`, `cor_media2016.prg` | Fora de escopo — custo médio de estoque, desabilitadas |

**Nota metodológica:** `libregime.prg` não trata de "regime tributário" no sentido de Simples/Lucro
Real/Presumido — é o módulo do **"Regime Especial" logístico-fiscal de transferência entre CDs** (Cajamar,
Extrema, ES, Paraíba). Suas funções de cálculo de imposto mais relevantes ao escopo (`ReverteICMSST`,
`Apl_ST_Transf_Interest`, `RetPisCofins`) foram todas mapeadas acima; o restante do arquivo (~10 mil
linhas) trata majoritariamente de fluxo logístico (romaneio, expedição, migração de pedido) sem fórmula
fiscal adicional relevante ao escopo deste documento.
