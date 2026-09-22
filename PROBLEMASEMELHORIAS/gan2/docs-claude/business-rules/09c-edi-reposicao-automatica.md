# Domínio: EDI de Reposição Automática (Estoque/Vendas para Fornecedores)

> Engenharia reversa de regras de negócio (não modelo de dados) a partir do código-fonte xHarbour/Harbour
> do GAN (Fast Shop). Escopo primário: `edi.prg`, `ediimp.prg`, `edi_svendas.prg`, `cm_most_estoq.prg`,
> `gan_467.prg` (tela de manutenção `EDICPG`), `gan_supply.prg` (carga em massa `EDICPG`/`EDIASPACK` e
> consulta de fornecedor). Complementado — porque o algoritmo de cálculo de "quanto repor" **não mora**
> em nenhum dos arquivos acima — por `edifat.prg` (motor de geração automática de pedido de compra) e
> pelas funções `ChkSaldoEDI`/`AtuSaldoEDI`/`RetSaldoEDI`/`ChkDispEDI`/`PedidoEDI`/`Posicione` de
> `ganlib4.prg:6011-6684` (gate de venda no PDV contra o saldo negociado com o fornecedor), sem as quais
> `EDIDISP` não faz sentido nenhum. `PegaDiasPack()` (`ganlib5.prg:39719`) também foi lida por ser citada
> nas três rotinas de tela do escopo.
>
> Convenção: toda regra cita `arquivo.prg:linha`. Trechos deduzidos sem confirmação literal no código
> estão marcados **[INFERÊNCIA]**. Mensagens de erro/alerta são citadas literalmente entre aspas.
>
> **Achado central do escopo**: o levantamento de Fase 1 (`data-model/02-fiscal-entrada-edi-compras.md`)
> tratou `EDIEST`/`EDIVEN`/`EDIGER`/`EDICPG`/`EDIDISP` como um único motor de "reposição automática". A
> leitura do corpo das rotinas mostra que são **dois motores distintos**, que só compartilham
> `EDICPG`/`EDIGER` como configuração comum:
>
> 1. **Motor "EDI"** (`edi.prg`, executor `EDIGER.EXECUTOR = "EDI"`) — **não calcula quantidade a
>    repor**. Ele apenas consolida estoque (`EDIEST`) e vendas (`EDIVEN`/`EDITOT`) e exporta arquivos
>    texto de posição de estoque/vendas para os fornecedores — um relatório periódico no estilo VMI
>    (Vendor Managed Inventory), onde a decisão de quanto repor fica do lado do fornecedor.
> 2. **Motor "EDIFAT"** (`edifat.prg`, executor `EDIGER.EXECUTOR = "EDIFAT"`) — é quem **de fato
>    calcula** a quantidade a pedir (fórmula de cobertura de estoque baseada em `EDICPG.GDAY`/
>    `GDIASVENDA`, usando o histórico de vendas gravado por `edi_svendas.prg` na tabela irmã `EDISVEN`,
>    não em `EDIVEN`) e **gera e auto-aprova o pedido de compra** (tabelas `JCADOC`/`JCOMP`), sem gate
>    humano.
>
> `EDIDISP`, por sua vez, não é uma "lista de produtos participantes do EDI" — é um **livro-razão de
> saldo negociado com o fornecedor** (quanto ele disponibilizou vs. quanto já foi vendido), usado para
> **bloquear vendas no PDV/pré-venda** quando o saldo acaba, função completamente diferente das duas
> anteriores. Essas descobertas revisam a interpretação da Fase 1 em vários pontos — assinalados como
> **[CORREÇÃO Fase 1]** abaixo.

---

## Visão geral do pipeline

```
edi_svendas.prg  ──► EDISVEN (EQTVENDMED = venda média/dia ajustada por ruptura+sazonalidade, × GDAY)
                          │
edifat.prg  ── lê EDICPG.GOC/GDAY/GDIASVENDA + EDISVEN ──► EDICPG.GQTDPEDEDI (qtd. sugerida)
     │
     └─ nCobertura := MAX(GQTDPEDEDI, GEST_MIN)
        nCalc      := nCobertura − estoque líquido disponível (tmpx->eqte_atu + trânsito − bloqueios − demo)
        qtd pedido := nCalc − (já pendente de recebimento em OCs abertas)
        ├─ se >=1 → grava/atualiza EDIFAT (pendência) → gera JCADOC/JCOMP (pedido de compra)
        └─ pedido nasce com status APROVADO_PARA_ENVIO_AO_FORNECEDOR (autor="SISTEMA") — sem aprovação humana

edi.prg (motor separado, executor "EDI")
     ├─ lê FRSAID/FRSCOMP/ERENT/ERECOMP (vendas e devoluções) ──► grava EDIVEN (por dia/filial/produto)
     ├─ lê ESTOQ/ESTOQLOC/EPEND/ETERC/emov ──► grava EDIEST (snapshot diário de estoque)
     ├─ sumariza EDIVEN → EDITOT (por filial+tabela+produto)
     └─ exporta arquivos texto (layouts 1-7, por EDIGER) com EDIEST/EDITOT para os fornecedores — não
        gera pedido, é só informação de estoque/venda (relatório estilo VMI)

ediimp.prg (motor de ENTRADA, sentido oposto)
     └─ importa arquivos texto DE fornecedores (disponibilidade negociada) ──► grava EDIDISP
          │
          └─ ganlib4.prg: ChkSaldoEDI/AtuSaldoEDI/ChkDispEDI/RetSaldoEDI consultam/consomem EDIDISP
             para liberar ou bloquear venda de produtos em regime de encomenda/pré-venda/venda futura
```

---

## `EDIEST` — snapshot de estoque gerado por `edi.prg`

### Geração (função `Main`, dentro do laço "Levanta quantidade de estoque")

Para cada filial (`aFiliais`) e cada linha de `ESTOQ` cujo fabricante está na lista de fabricantes ativos
no EDI (`aFabricantes`) e que tem parametrização em `EDICPG` (`edicpg->(DbSeek(estoq->efab+estoq->ecod+_cdsp))`),
a função `CalculaQtdeEstoque()` é chamada para apurar as sub-quantidades, e o resultado é gravado/somado em
`EDIEST` (`edi.prg:1197-1290`):

- `SCOD` = **fabricante(2) + código do produto**, não apenas o código do produto como a Fase 1 inferiu
  **[CORREÇÃO Fase 1]** — confirmado literalmente em `edi.prg:1214` (`aadd(aParamEstIns,estoq->efab+estoq->ecod)`)
  e `edi.prg:1237` (`scod with estoq->efab+estoq->ecod`).
- `SMIN := edicpg->gday` e `SMAX := edicpg->gday*2` — **não** são `EDICPG.GEST_MIN`/`GEST_MAX` como a
  Fase 1 supôs **[CORREÇÃO Fase 1]** (`edi.prg:1217-1218,1238-1239`). Ou seja, o arquivo enviado ao
  fornecedor informa "mínimo = dias de cobertura alvo" e "máximo = 2× os dias de cobertura", não os
  campos de estoque mínimo/máximo cadastrados manualmente em `EDICPG`.
- `SQTE` (quantidade disponível) = `RuaA + RuaI + PendenteRecebimento [+ PendenteExpediçãoVar quando não
  é o CD "6V"]` — fórmula confirmada literalmente no corpo de e-mail que o sistema envia junto do arquivo:
  `"Qtd Disponível = (Rua A + Rua I + NF Transito + Pend. Expedição Var)"` (`edi.prg:2713`).
- `SQTE_TOT` (estoque total) = `EstoqueFísico + PendenteExpediçãoCompra + NFemTrânsito + EstoqueTerceiros`
  — também confirmado literalmente: `"Estoque Total = (Estoque Físico + Pendente Expedição Cmp + NF em
  Transito + Estoque em Terceiros)"` (`edi.prg:2714`).
- `SQTE_MOST` = quantidade em mostruário (`QtdDisp("M",.t.)`, `edi.prg:1692`).
- Um segundo ponto de gravação (`GeraArquivoVendas`, `edi.prg:1862-1911`) cria/atualiza a mesma linha de
  `EDIEST` apenas para acumular `SQTEV` (quantidade vendida, vinda de `EDITOT->eqte`) e `SEAN`, caso a
  linha ainda não exista quando o layout de vendas é processado antes do de estoque.
- Tratamento especial "Just in Time" para a filial `"6V"` (CD Extrema): `RuaA := estoq->elocT+elocX`,
  `RuaI := 0`, `PendExpCmp := 0`, `Físico := estoq->elocT`, `Terceiros := 0`, `Mostruário := 0`
  (`edi.prg:1658-1699`) — regra específica de um CD, não generalizável aos demais.
- **Fator "TT" (sumarização no CD)**: para cada produto, o laço roda duas vezes (`For iTip := 1 to 2`,
  `edi.prg:1199`): `iTip=1` é gravado com `SFIL="TT"` (visão consolidada nacional, para fornecedores que
  só recebem estoque totalizado no CD) e `iTip=2` é gravado com `SFIL=<filial real>` (visão loja a loja,
  "ponto a ponto"/P2P) — controlado por `EDIGER.P2P` (`edi.prg:182-186,1204`).

### Expurgo

No início de cada execução diária (quando `pDataArquivo` está vazio, ou seja, processamento normal, não
reprocessamento manual): `DELETE FROM EDIEST WHERE SDT < (dDtFim-30)` e depois `DELETE FROM EDIEST WHERE
SDT = dDtFim` (remove o próprio dia antes de regravar, permitindo reprocessamento idempotente do dia
corrente) (`edi.prg:283-330`). Mesma lógica para `EDIVEN`.

---

## `EDIVEN` — histórico de vendas/devoluções gerado por `edi.prg`

### Vendas (movimentos de saída, `ecadmov->tfunc="S"` e `tedi`/`tedivf`)

Varre `FRSAID`/`FRSCOMP` (saídas do dia) das filiais, filtra pelos tipos de documento marcados como
"gera EDI" (`ECADMAT.TEDI`) ou "gera EDI VF" (`TEDIVF`) em `ECADMOV`, e só considera o produto se ele
está parametrizado em `EDICPG` (`edicpg->(DbSeek(cCodPro+_cdsp))`, `edi.prg:448,572`). `EQTE` é
incrementado com a quantidade vendida; `EQTEVF` idem para o subconjunto "venda futura" (`edi.prg:487-532`).

### Devoluções (`ecadmov->tfunc="E"`)

Mesma varredura, mas sobre `ERENT`/`ERECOMP`, e **subtrai** de `EQTE`/`EQTEVF` (`edi.prg:830-834,
956-960,1106-1110`) — ou seja, `EDIVEN` acumula venda líquida (venda − devolução) do dia por
filial+tabela+produto+CNPJ do cliente.

### Bug confirmado: comparação com variável errada em 3 blocos quase-duplicados

Nos três blocos de devolução (via `EDIFAT`/Oracle a partir de `hRegtp`, e os dois blocos legados a partir
de `erent`/`erecomp`), a condição que decide se `EQTEVF` deve ser decrementado usa, na ramificação
`ElseIf`, a variável **errada**: em vez de testar o tipo de documento do registro de devolução que está
sendo processado (`hRegtp:ttipdoc` ou `erent->ttipdoc`), o código testa `frsaid->stipdoc` — que nesse
ponto contém o tipo de documento da **nota de venda original** (deixado no alias por um `DbSetOrder`/
`DbSeek` anterior), não o tipo de documento da devolução:

```
If myat(hRegtp:ttipdoc,_TipoMvtoVF)>0
   If hRegtp:ttipdoc != "RR"
      ediven->eqtevf := ediven->eqtevf - hRegtp1:reqte
   Elseif frsaid->stipdoc == "RU"        ' deveria ser hRegtp:ttipdoc == "RU"
      ediven->eqtevf := ediven->eqtevf - hRegtp1:reqte
   EndIf
```
(`edi.prg:821-829`, repetido em `edi.prg:947-955` e `edi.prg:1097-1105`). Como as duas ramificações do
`If`/`ElseIf` fazem exatamente a mesma coisa (subtraem `reqte`), o efeito prático do bug é limitado — mas
indica que a condição `!= "RR"` nunca de fato exclui o caso `"RU"` pela via pretendida, e sim por
coincidência de efeito colateral. **[INFERÊNCIA]**: parece um copy-paste do bloco de `Insert` Oracle
(onde `frsaid->stipdoc` é usado corretamente em outro contexto) para dentro do bloco de atualização de
memória, sem ajustar a variável.

### Bug confirmado: SQL de `EDIVEN` usa variável não declarada em `ediimp.prg`

Não é em `edi.prg`, mas no mesmo domínio: em `ediimp.prg:302`, dentro de `EDI_Ler_TXT()`, o `INSERT`
Oracle da ramificação "já existe registro de hoje, duplicar" é montado na variável `cSqlIns` (com `aadd`
em `aParamIns`), mas a chamada executa `Query(cSql,{aParamIns},.t.,,,2)` — **`cSql` nunca é atribuída
nesta função** (só `cSqlIns`/`cSqlIns2`/`cSqlUpdt` são `Local` declaradas, `ediimp.prg:243`). Na prática,
`cSql` é uma variável pendurada (herdada de escopo público/privado de outra rotina, se existir, ou `NIL`),
então esse `INSERT` Oracle específico (duplicar registro de `EDIDISP` no mesmo dia) provavelmente falha
silenciosamente ou grava lixo quando a tabela está em modo Oracle — o caminho DBF local (`EDIDISP->(
DbAppend())`) logo abaixo continua funcionando independentemente, o que provavelmente mascarou o bug em
homologação.

### Sumarização em `EDITOT`

Ao final do processamento diário, `edi.prg:1312-1374` varre `EDIVEN` do dia e consolida por
`EFIL+ETAB+EFIL_VDA+ECOD` em `EDITOT` (somando `EQTE`, substituindo `EQTEVF` — não somando, ver
`edi.prg:1356` `EQTEVF = ?` vs `EQTE = EQTE + ?`, **assimetria não documentada**: `EQTEVF` é
sobrescrito pelo último valor de `EDIVEN`, não acumulado como `EQTE`). `EDITOT` é a fonte usada pelos
layouts de arquivo de vendas (`GeraArquivoVendas`) e pelo cálculo de `SQTEV` em `EDIEST`.

---

## `EDIGER` — configuração de execução por executor/fornecedor

Confirma a leitura da Fase 1: chave de negócio é `EXECUTOR + CODCONF`. Achados adicionais:

- **`EXECUTOR` distingue os dois motores**: `"EDI"` (relatório de estoque/venda, processado por
  `edi.prg`) vs. `"EDIFAT"` (cálculo e geração automática de pedido, processado por `edifat.prg`). A
  função `fornedi()` (`gan_467.prg:57660-57692`) valida, antes de gravar um `EDICPG` pela tela, que o
  fornecedor tem um `EDIGER` com `EXECUTOR="EDIFAT"` — caso contrário emite o alerta literal **"O
  fornecedor "+pCodFor+" nao participa do ressuprimento automatico."** e recusa a gravação.
- **`LAYOUT`** define qual gerador de arquivo roda (`edi.prg:1376-1402`): `1`/`4` = `GeraArquivoVendas`
  (arquivos `sr*`, layout 4 gera um arquivo por fornecedor quando o CNPJ é diferente); `2`/`5` =
  `GeraArquivoEstoque` (arquivos `in*`); `3` = `GeraArquivoLayout3` (arquivos `av*`, devoluções/avarias);
  `6` = `GeraArquivoVendasIntel`; `7` = `GeraArquivoEstoqueIntel` (integração específica com o fabricante
  Intel, usando `EFHCARAC`/`EFHPROD` — dados de especificação técnica do produto, não genéricos).
- **`DAY2RUN`**: string de dígitos onde cada caractere é um dia da semana (`1`-`7`, formato `Dow()` do
  Harbour); testado com `Str(dow(dDtProc),1) $ ediger->day2run` (`edi.prg:189,219,233`) — se vazio, roda
  todos os dias (`edi.prg:1786` `.or. empty(ediger->day2run)`).
- **Provisionamento automático de `EDIGER`/`EDIGERCP`**: a rotina de carga em massa de parâmetros JIT
  (`gan_supply.prg:23331-23353`, acionada ao importar um CSV de parametrização) cria automaticamente um
  registro `EDIGER` (com `LAYOUT:=1`, `P2P:=.T.`, `SUMFRET:=.T.`, `TIPPED:="001"`, `EXECUTOR :=
  IIF(cedi="S","EDI","EDIFAT")`) quando o fornecedor informado ainda não tem configuração — ou seja,
  `EDIGER` não é só cadastrado manualmente, pode nascer implicitamente de uma carga de planilha.

---

## `EDICPG` — parametrização de reposição por produto/CD

### Manutenção manual (`gan_467.prg`, opção "EDI - DADOS PARA RESSUPRIMENTO AUTOMATICO")

Tela confirma literalmente o propósito de negócio (título da tela, `gan_467.prg:45650`). Campos editáveis
e seu rótulo em tela (`gan_467.prg:45654-45656,45729-45743`):

| Campo | Rótulo na tela |
|---|---|
| `GOC` | "s/n" (participa do EDI) |
| `GDAY` | "Dias de Cobertura" |
| `GDIASVENDA` | "Dias de Venda para Calculo" |
| `GEST_MIN` | "Qtd.Estoque Minimo" |
| `GEST_MAX` | "Qtd.Estoque Maxima" |
| `GEMB_M` | "Embalagem Master" |
| `TIPOMOV` | "Tipo do movimento" (validado contra `MOVREGIME`) |

Toda alteração é logada campo a campo via `Grava_Log_Supply("A","SUPRI9_1","EDICPG.DBF",...)`
(`gan_467.prg:45768-45781`) — histórico consultável pela própria tela (`<Alt-H>` →
`Gestao_Supply_Log_Alt_EDICPG`). A gravação exige confirmação explícita do operador (`sn("Confirma
gravacao dos dados (S/N) ? ")`, `gan_467.prg:45756`) **e** que o fornecedor esteja habilitado no EDIFAT
(`fornedi(cForn)`, `gan_467.prg:45760`) — este é o único ponto do domínio com um gate humano real.

### Carga em massa (`gan_supply.prg`, opção "JIT")

Importa CSV com todos os campos acima (mais `GFORN`, `GCPGTO`, alíquotas, `GMERC`/`GMERCLIQ`/`GFRET`) e
grava direto em `EDICPG`, sem tela de confirmação linha a linha — valida apenas formato/cabeçalho do
arquivo (`Supply_Valida_Cabecalho`) e datas de vigência; erros de linha são listados e a linha é
descartada, mas linhas válidas são gravadas imediatamente (`gan_supply.prg:23260-23346`). Grava também em
`JIT_LOG` (auditoria) e, se o canal GIA estiver ativo, integra `EDIASPACK` (dias de pack) para os canais
externos (`gia_IntegraDiasPack`, `gan_supply.prg:23383-23391`).

### `GOC` — o que de fato controla

**[CORREÇÃO Fase 1]**: a Fase 1 supôs "indicador de usa código de barras/ocorrência". A leitura do
código mostra, de forma consistente em `edifat.prg:141-167`, `edi_svendas.prg:154,226`,
`cm_most_estoq.prg:281,728,741`, que `GOC` é o **flag mestre de participação do produto/CD no cálculo
automático de reposição** — sem ele (`.F.`), o produto é ignorado tanto pelo cálculo de `GQTDPEDEDI`
quanto pela apuração de venda média em `edi_svendas.prg` (que grava log `"CD+PRODUTO RECUSADO NO EDICPG
" + cCd + "/" + cCodPro`). **[INFERÊNCIA quanto ao significado exato da sigla]**: possivelmente "Gera
Ordem de Compra" — não confirmado literalmente em nenhum comentário lido.

---

## O algoritmo completo de cálculo de "quanto repor"

Este é o núcleo que a Fase 1 não conseguiu localizar em `EDIEST`/`EDIVEN`/`EDICPG` porque **não está
nessas tabelas** — está em `edifat.prg`, usando a tabela irmã `EDISVEN` (não `EDIVEN`).

### Passo 1 — média de venda ajustada por ruptura e sazonalidade (`edi_svendas.prg`)

Diariamente, para cada combinação produto+CD vendida no dia anterior via tipos de documento
"VM_VF_N1_MF_" (venda mostruário/venda futura/nível 1/mostruário futuro), grava a venda bruta em
`EDISVEN.EQTE` (`edi_svendas.prg:182-267`). Em seguida, `f_Calcula_Venda_Media()`
(`edi_svendas.prg:306-660`) retrocede no tempo em janelas de `EDICPG.GDIASVENDA` dias procurando:
- se há **sazonalidade cadastrada** (`SUPPLY_SAZONAL`, status `'A'`) cobrindo o período — se sim, marca a
  data de início da sazonalidade e loga `"CD+PRODUTO " + cCd + "/" + cCodPro + " COM SAZONALIDADE EM " +
  dtoc(dStartPes)`;
- senão, se há **ruptura de estoque** (dia em que a loja e o CD estavam com `EST_DIA.EQTE <= 1`) dentro da
  janela — se sim, usa o parâmetro de régua `_periodo_ruptura` como janela alternativa e loga
  `"CD+PRODUTO " + cCd + "/" + cCodPro + " COM RUPTURA EM " + dtoc(dStartPes)"`, retrocedendo até achar a
  última data com venda/estoque real (`VMBASE`/`EST_DIA`/`EDISVEN`) para não contaminar a média com dias
  de "venda zero por falta de produto".

Ao final (`Fecha_edi_svendas()`, `edi_svendas.prg:663-723`), grava em `EDISVEN.EQTVENDMED` (D-1):

```
nTotVen := (nTotVenAcumulado / diasComVendaComputados) * EDICPG.GDAY
' se houver sazonalidade de compra cadastrada (SUPPLY_SAZONAL.SZPERAJU):
nTotVen += ABS(nTotVen * SZPERAJU) / 100
```

Ou seja, `EQTVENDMED` já é uma **projeção de estoque necessário para `GDAY` dias**, não uma venda média
diária pura — o nome do campo é enganoso (parece "venda média", mas já está multiplicado pela cobertura).

### Passo 2 — quantidade sugerida `GQTDPEDEDI` (`edifat.prg:140-183`)

Para cada linha de `EDICPG` com `GOC = .T.` e `GDAY > 0`:

```
DbSeek EDISVEN em (GCOD+GCD, retrocedendo GDIASVENDA dias a partir de hoje)
para cada linha encontrada:
   se EQTVENDMED não é vazio → soma em nTotVenRup   (usa a projeção já ajustada por ruptura)
   senão                     → soma o EQTE bruto em nTotVen

nQtdPedEdi := ((nTotVenRup + nTotVen) / GDIASVENDA) * GDAY
```
(`edifat.prg:151-160`). Se `GOC=.F.` ou `GDAY<=0`, `nQtdPedEdi := 0`. O resultado é gravado em
`EDICPG.GQTDPEDEDI` apenas se mudou (`edifat.prg:168-177`).

**Observação de duplicidade**: `GDAY` é usado **duas vezes** na cadeia — uma vez dentro de
`EQTVENDMED` (Passo 1) e de novo aqui — mas como as duas fontes (`EQTVENDMED` vs. `EQTE` bruto) são
somadas em variáveis diferentes e o `EQTVENDMED` já vem multiplicado por `GDAY`, a fórmula final mistura
uma parcela "em unidades de estoque para `GDAY` dias" com uma parcela "em unidades de venda diária bruta"
antes de dividir tudo por `GDIASVENDA` e multiplicar de novo por `GDAY` — **[INFERÊNCIA]**: isso sugere
que a parcela `nTotVenRup` (vinda de `EQTVENDMED`) está sendo processada pela fórmula como se fosse venda
bruta do período, quando já é uma projeção — um duplo ajuste por `GDAY` sempre que existe `EQTVENDMED`
para o produto. Candidato a inconsistência a validar com o time de supply antes de portar.

### Passo 3 — quantidade líquida a pedir e criação do pedido (`edifat.prg:1080-1230`)

```
nCobertura := IIf(GQTDPEDEDI < GEST_MIN, GEST_MIN, GQTDPEDEDI)     ' o maior dos dois

nCalc := nCobertura - (eqte_atu + eqtd_nfts - bloq2 - elocp - edanif - elocq - elocb - edemo)
         '            estoque físico + em trânsito - bloqueios diversos - locado/danificado - demonstração

se nCalc > 0:
   nAReceber := soma de JCOMP pendente (pedidos já feitos, não recebidos/cancelados/expedidos) para o
                mesmo produto, filtrado pelo CD do executor (ou pela lista de filiais do CD, se
                ALLFILS=.T.)
   qtd_final := nCalc - nAReceber
   se qtd_final >= 1:
      se já existe uma pendência EDIFAT aberta (OCPED=0, TJT=.F.) para este produto → atualiza TQTE
      senão → cria novo registro EDIFAT (TQTE := qtd_final, TUNIT := EDICPG.GMERC)
```

Esses registros `EDIFAT` pendentes (`OCPED=0`) são depois convertidos em pedido de compra real
(`JCADOC`/`JCOMP`) mais adiante na mesma rotina (`edifat.prg:1420-1650`).

### Passo 4 — pedido nasce **sem aprovação humana**

Ao gravar `JCADOC` (cabeçalho do pedido), os campos de aprovação são todos preenchidos
automaticamente: `OCAPROV1 := "EDI"`, `OCAPROV2 := "SISTEMA"`, `OCAPROV3 := "GAN"`, `OCUSER :=
"SISTEMA"`, e o item (`JCOMP.PAUTOR := "SISTEMA"`) — e imediatamente após gravar, a rotina chama
`EDI_StatusPedido(nFir, nNumped, 'jcadoc', APROVADO_PARA_ENVIO_AO_FORNECEDOR)` (`edifat.prg:1550,1589,
1701,1739`). `APROVADO_PARA_ENVIO_AO_FORNECEDOR` é a constante `2` de `supply.ch:3`, que faz parte de uma
máquina de estados que **tem** um estado anterior `PENDENTE_APROVACAO = 1` (`supply.ch:2`) — mas o pedido
EDI nunca passa por ele; nasce direto no estado "aprovado". **Ver seção de anti-padrões abaixo.**

---

## `EDIDISP` — livro-razão de saldo negociado com o fornecedor (não "lista de produtos EDI")

### O que de fato é

**[CORREÇÃO Fase 1]**: não é um cadastro de "produtos participantes com status de aprovação" — é o
**saldo diário que cada fornecedor declarou ter disponível** para um produto (regime de pré-venda/
encomenda/venda futura), decrementado à medida que o GAN vende esse saldo, usado para **bloquear a
venda** quando o saldo acaba. Confirmado pelo comentário de cabeçalho do próprio arquivo importador:
`"Importacao de arquivos de disponibilidade de estoque do fornecedor"` (`ediimp.prg:6`).

### Entrada de dados: `ediimp.prg` (importação diária de arquivo texto do fornecedor)

Lê arquivos texto de layout fixo (registros `H`=header com `dDtGera`, `01`=pedido, `02`=item,
`T`=trailer) do diretório `/home2/mercador/recebidos/` (produção) e grava/atualiza `EDIDISP` por
`DCODCONF+DEAN` (`ediimp.prg:229-440`). Campos principais por linha `02`:

- `DQTE` (`Val(Substr(cLntxt,28,6))`) — quantidade disponibilizada pelo fornecedor.
- `DSTATUS` (`Val(Substr(cLntxt,26,2))`) — código de situação do item enviado pelo fornecedor.
- `DDTNEG` (`Substr(cLntxt,34,8)`) — data negociada de entrega/disponibilidade.
- Se a data de negociação recebida é **anterior** à data do último arquivo já processado
  (`dDtNego < EDIDISP->dDtArq`), o sistema **descarta a data recebida** (grava em branco) e registra o
  produto na lista de e-mail de alerta de "data inválida" (`ediimp.prg:277-280`).
- Se o arquivo recebido é mais antigo que um já processado (`dDtGera < EDIDISP->dDtArq`), o processamento
  do arquivo inteiro é abortado (`Exit`, `ediimp.prg:273-275`) — proteção simples contra reprocessar
  arquivo fora de ordem, mas que aborta o arquivo inteiro, não só a linha.

### Efeitos colaterais automáticos da importação (sem revisão humana)

1. **Bloqueio de venda do produto**: `MAT->MBLOQPE := (EDIDISP->DSTATUS == 2)` (`ediimp.prg:415-420`) —
   toda vez que o fornecedor envia `DSTATUS=2` para um produto, o GAN bloqueia esse produto para pedido
   (`MBLOQPE`) automaticamente, no mesmo processamento batch, sem revisão.
2. **Atualização de previsão de entrega de pedidos pendentes**: para todo `JCOMP` do produto ainda não
   atendido (`!PATEND`), `PDTPREV := EDIDISP->DDTNEG + 1` (`ediimp.prg:426-435`) — a data prometida ao
   cliente é recalculada automaticamente a partir do que o fornecedor informou, sem intervenção do
   comprador.
3. **Carga-zero / produto ausente do arquivo do dia**: se o fornecedor não manda arquivo nenhum num dia
   em que já tinha mandado antes, `EDI_Carga_Zero()` duplica os registros existentes zerando o saldo
   restante (`nSaldo := DQTE-DUSADO`) para a data de hoje (`ediimp.prg:538-610`); se manda arquivo mas
   omite produtos que antes estavam presentes, `EDI_Carga_Produtos_Faltantes()` faz o mesmo, mas primeiro
   abate a quantidade "vendida em condição boleto" ainda pendente (`Qde_Prod_Boleto`) do saldo remanescente
   antes de duplicar (`ediimp.prg:645-733`) — nos dois casos, produtos com `DQTE=0 .and. DUSADO=0` são
   descartados (considerados fora de oferta).
4. **Expurgo**: registros com `DDTVAL < hoje-30 E DDTNEG < hoje-30` são apagados (`ediimp.prg:198-212`) —
   nota: é "E" (`.and.`), não "OU" — um registro só é removido quando as duas datas estão velhas.

### Consumo: gate de venda no PDV/pedido (`ganlib4.prg`)

- **`ChkSaldoEDI(cCodProd, nQde)`** (`ganlib4.prg:6011-6100`): soma o saldo disponível
  (`DQTE-DUSADO-DBOLETOS`) de todos os fornecedores/registros do produto válidos para hoje
  (`DDTVAL=Date()`); se a soma for menor que a quantidade pedida **e** nenhum registro tiver
  `DLIMITAVF="N"` (ver abaixo), bloqueia com o alerta literal: `"Saldo de Disponibilidade EDI do
  fornecedor ^insuficiente para o produto " + cCodProd + "^Solicitado: "+Str(nQde,5)+"^Disponivel:
  "+Str(nDisponivel,5)"`. Se o produto não tem nenhum registro em `EDIDISP` para hoje, alerta **"Produto
  nao encontrado na disponibilidade EDI"** mas não bloqueia a venda por si só (o bloqueio depende de
  `lRet`, que só vira `.F.` dentro do `If len(aForn)>0`).
- **`AtuSaldoEDI(cCodProd, nQde, lBoleto)`** (`ganlib4.prg:6104-6280`): dá baixa no saldo (`DUSADO +=
  nQde`) escolhendo primeiro o(s) fornecedor(es) com maior saldo disponível (`ASort` decrescente por
  saldo), depois qualquer fornecedor com `DLIMITAVF="N"`, e por fim força a baixa no primeiro registro
  mesmo que fique negativo — nesse caso dispara e-mail de alerta com corpo contendo **"nao tem saldo
  disponivel junto ao fornecedor"** e as quantidades vendida/disponível/faltante.
- **`ChkDispEDI(cProduto, nQdeDesejada, dDataDesejada, nDiasPack, lSemMsg)`** (`ganlib4.prg:6569-6681`):
  usado para encomenda/pré-venda com data de entrega específica. Se o produto não está em `EDIDISP`,
  cai na regra genérica de "dias de pack" (`Date()+nDiasPack >= dDataDesejada` → recusa com **"Nao ha
  campanha de Pre-Venda, Encomenda e^sem dias pack para a data desejada"**). Se está, calcula saldo total
  e saldo específico dos fornecedores cuja `DDTNEG+nDiasPack` atende a data desejada; sem isso, recusa com
  **"Nao teremos o produto "+cProduto+"^na data solicitada: "+DToC(dDataDesejada)"**; com saldo
  insuficiente no total ou na data, recusa com as mensagens de saldo insuficiente já citadas.
- **`DLIMITAVF`** — **[CORREÇÃO Fase 1]**: a Fase 1 listou dois nomes candidatos, `DLIMITAVDF` e
  `DLIMITAVF`, como baixa confiança. A leitura do código confirma que o campo real e efetivamente lido/
  gravado em todo lugar é **`DLIMITAVF`**; `DLIMITAVDF` aparece **uma única vez**, dentro de um
  comentário em `ganlib4.prg:6502` (provável erro de digitação do autor do comentário, não um campo
  real). Semântica: quando pelo menos uma ocorrência do produto tem `DLIMITAVF="N"`, a venda **não** é
  limitada pelo saldo EDI (libera venda mesmo sem saldo confirmado) — "VF"/"MF" = Venda Futura/
  Mostruário Futuro, conforme o comentário de `RetSaldoEDI` (`ganlib4.prg:6502`).

### `DSTATUS` — valores confirmados por uso em tela (`cm_most_estoq.prg:754-769`)

| Valor | Significado exibido ao operador |
|---|---|
| `0` ou `>3` | "Nao Liberado !!!" |
| `1` | "Liberada p/Venda" |
| `2`, com `DDTNEG` vazio | "Venda Bloqueada" |
| `2`, com `DDTNEG` preenchido | "Venda c/Previsao de Entrega para " + `DDTNEG+nDiasPack` |
| outro (ex. `3`) | "Quant.Limitada p/Venda" |
| `nDiasPack = 0` (de `EDIASPACK`, via `PegaDiasPack()`) | "Venda Bloqueada (Pack 0)" — sobrepõe as regras acima |

`PegaDiasPack(nfir, cd, cProduto)` (`ganlib5.prg:39719-39768`) é uma tabela auxiliar separada
(`EDIASPACK`, fora do escopo formal) — dias de espera entre a negociação (`DDTNEG`) e a disponibilidade
real, específico por empresa+filial/CD+produto.

---

## Painel do operador (`cm_most_estoq.prg`) — como o algoritmo é exposto ao usuário

A tela de "Posição de Estoque" exibe, para operadores do grupo comercial/e-commerce (`_gnegocio`/
`_ecommerce`) ou `master`, um bloco `"[ EDI ]"` por filial/CD onde o produto está parametrizado em
`EDICPG` (`cm_most_estoq.prg:771-800`):

- Se `GEST_MIN` está preenchido, mostra **"Trabalhando com estoque minimo de :"+GEST_MIN** — ou seja, a
  tela já denuncia na interface que existe um modo "estoque mínimo fixo" que **sobrepõe** o modo "cálculo
  por dias de venda" quando configurado, confirmando a mesma regra vista em `edifat.prg` (`nCobertura :=
  MAX(GQTDPEDEDI, GEST_MIN)` — aqui, porém, a tela dá a entender que é OU um OU outro, não um máximo;
  **[INFERÊNCIA]**: a regra de exibição na tela é uma simplificação did��tica, a regra de cálculo real
  (edifat.prg) é o máximo dos dois).
- Senão, recalcula ao vivo, a partir de `VMCOD` (mais uma tabela de vendas, fora do escopo formal, usada
  aqui só para exibição): `"Total vendido nesses ultimos "+GDIASVENDA+" dias"`, `"Estoque medio ...
  dias"` (`= total/GDIASVENDA`), `"Estoque para os proximos "+GDAY+" dias"` (`= média × GDAY`) — a mesma
  fórmula de "cobertura" do Passo 2 do algoritmo, mas calculada com uma fonte de vendas diferente
  (`VMCOD`, não `EDISVEN`) só para fins de exibição em tela — **mais uma fonte de venda distinta
  (EDIVEN/EDITOT para arquivo, EDISVEN para o cálculo real, VMCOD para a tela) que soma ao mesmo domínio
  conceitual "vendas recentes do produto" sem uma tabela única de verdade.**
- Se o produto não tem `EDICPG.GOC=.T.` com registro em `EDIDISP` casando pelo EAN: **"Produto sem
  informacoes automaticas EDI"** / **"confirmar data de entrega com a area comercial"**. Se o produto
  nem está em `EDICPG` (nenhuma linha com `GOC=1`): **"Produto fora do EDI, confirmar data de entrega
  com a area comercial"**.

---

## Mensagens de erro/alerta literais (consolidado)

| Mensagem | Origem | Contexto |
|---|---|---|
| `"Produto nao encontrado na disponibilidade EDI"` | `ganlib4.prg:6057,6080` | `ChkSaldoEDI`: produto sem linha em `EDIDISP` para hoje. |
| `"Saldo de Disponibilidade EDI do fornecedor ^insuficiente para o produto ..."` | `ganlib4.prg:6090-6093,6661-6664,6669-6673` | Saldo negociado insuficiente (`ChkSaldoEDI`/`ChkDispEDI`). |
| `"...nao tem saldo disponivel junto ao fornecedor..."` | `ganlib4.prg:6239-6244` | Corpo do e-mail quando `AtuSaldoEDI` força saldo negativo. |
| `"Nao ha campanha de Pre-Venda, Encomenda e^sem dias pack para a data desejada"` | `ganlib4.prg:6613` | `ChkDispEDI`: produto sem `EDIDISP` e prazo de pack não atende. |
| `"Nao teremos o produto "+cProduto+"^na data solicitada: ..."` | `ganlib4.prg:6655-6657` | `ChkDispEDI`: nenhum fornecedor atende a data desejada. |
| `"O fornecedor "+pCodFor+" nao participa do ressuprimento automatico."` | `gan_467.prg:57689` | `fornedi()`: fornecedor sem `EDIGER.EXECUTOR="EDIFAT"`. |
| `"CD+PRODUTO RECUSADO NO EDICPG " + cCd + "/" + cCodPro` | `edi_svendas.prg:156,228` | Produto sem `GOC`/`GDIASVENDA`/`GDAY` válidos — excluído do cálculo de venda média. |
| `"CD+PRODUTO ... COM SAZONALIDADE EM ..."` / `"... COM RUPTURA EM ..."` | `edi_svendas.prg:384,443` | Log informativo do ajuste de janela de cálculo de venda média. |
| `"Tabela nao Inclusa no EDI: "` | `edi.prg:2303` | `FilialVenda()`: tabela de venda sem mapeamento em `EDITAB`/`Ret_filtb`. |
| `"Saldo EDI Negativo !!!"` | `ediimp.prg:509` | Assunto do e-mail quando a carga de arquivo deixa `DUSADO > DQTE`. |
| `"Qtd Disponível = (Rua A + Rua I + NF Transito + Pend. Expedição Var)"` / `"Estoque Total = (...)"` | `edi.prg:2713-2714` | Corpo do e-mail explicativo enviado junto do arquivo de estoque ao fornecedor — única definição textual oficial das fórmulas de `SQTE`/`SQTE_TOT`. |
| `"EDI - DADOS PARA RESSUPRIMENTO AUTOMATICO"` | `gan_467.prg:45650` | Título da tela de manutenção de `EDICPG`. |
| `"Nao Liberado !!!"` / `"Liberada p/Venda"` / `"Venda Bloqueada"` / `"Venda c/Previsao de Entrega para ..."` / `"Quant.Limitada p/Venda"` / `"Venda Bloqueada (Pack 0)"` | `cm_most_estoq.prg:754-769` | Tradução em tela dos valores de `EDIDISP.DSTATUS`/`EDIASPACK`. |
| `"Produto sem informacoes automaticas EDI"` / `"Produto fora do EDI, confirmar data de entrega com a area comercial"` | `cm_most_estoq.prg:803-804,812` | Produto sem parametrização/participação EDI, exibido em tela ao operador. |

---

## Comentários do autor / sinais de dívida técnica

- `edi.prg:463,587,763,889,1039,1204`: `"*** Aqui eh definido se existe sumarizacao no CD ou nao"` —
  comentário repetido 6 vezes (um por bloco quase-idêntico de venda/devolução/estoque), reforçando que o
  arquivo inteiro é construído por duplicação de um mesmo padrão em vez de uma função compartilhada — é a
  origem estrutural do bug de `frsaid->stipdoc` citado acima (um bloco foi copiado e um detalhe não foi
  ajustado).
- `edi.prg:17`: `LOCAL _TipoMvtoVF := "" //Jeison Oliveira - Demanda FSOUT00000794 - data 29/11/11` — o
  suporte a `EQTEVF`/venda futura foi um adicional posterior (2011) a um motor que já existia só para
  `EQTE`; explica por que o tratamento de `EQTEVF` é sempre "colado" ao lado do de `EQTE` em vez de
  unificado.
- `edifat.prg:1082-1083`: `"********** Verificar se o produto requer reposicao automatica ********** e
  se o estoque esta abaixo do minimo"` — comentário confirma a intenção de negócio da fórmula de
  `nCalc`, mas não documenta a regra real de "`GQTDPEDEDI` vs. `GEST_MIN`" citada acima como `MAX`.
- `cm_most_estoq.prg:751-753,719-724`: bloco de código comentado que deixa visível uma versão anterior,
  mais simples, do teste `lehEDI` (bastava `EDICPG.GOC=.T.` para qualquer CD) — a versão ativa exige
  adicionalmente casar `EDIDISP` pelo EAN, sinal de refinamento posterior sem remover o código antigo.

---

## Pontos que exigem validação humana antes de reescrever em Java

1. **Auto-aprovação de pedido de compra sem gate humano** (`edifat.prg:1537-1550` e ocorrências
   análogas): o pedido de reposição nasce com `OCAPROV1/2/3 = "EDI"/"SISTEMA"/"GAN"` e status
   `APROVADO_PARA_ENVIO_AO_FORNECEDOR`, pulando o estado `PENDENTE_APROVACAO` que existe na própria
   máquina de estados (`supply.ch`). Confirmar com o time de compras/supply se isso é intencional
   (fornecedor "de confiança", volume baixo o suficiente para não precisar de alçada) ou uma lacuna de
   controle a corrigir no sistema novo — especialmente porque o valor financeiro do pedido
   (`TUNIT := EDICPG.GMERC`) não passa por nenhuma checagem de alçada visível neste código.
2. **Fórmula de `GQTDPEDEDI` com possível dupla contagem de `GDAY`** (seção "Passo 2" acima): quando o
   produto tem `EDISVEN.EQTVENDMED` preenchido (já projetado para `GDAY` dias no Passo 1), a fórmula do
   Passo 2 volta a dividir por `GDIASVENDA` e multiplicar por `GDAY` como se fosse venda bruta. Validar
   com o time de supply se o resultado observado em produção bate com o esperado, ou se há uma
   superestimação sistemática da quantidade de reposição para produtos com histórico de ruptura/
   sazonalidade.
3. **Três fontes de "venda recente" distintas para o mesmo conceito de negócio**: `EDIVEN`/`EDITOT`
   (usado só para os arquivos enviados ao fornecedor via `edi.prg`), `EDISVEN` (usado pelo cálculo real
   de reposição em `edifat.prg`) e `VMCOD` (usado só para exibição em `cm_most_estoq.prg`). Confirmar se
   essas três fontes deveriam estar sincronizadas e não estão (risco de a tela mostrar um número
   diferente do que o motor de cálculo realmente usou), antes de decidir se a reescrita unifica em uma
   única fonte de vendas.
4. **Bug de variável em `ediimp.prg:302`** (`Query(cSql,...)` usando variável não declarada em vez de
   `cSqlIns`): confirmar com o DBA se o caminho Oracle deste ramo específico (duplicar `EDIDISP` quando
   já existe registro do dia) de fato nunca funcionou, e se isso teve algum impacto observável em
   produção (ex.: saldo de disponibilidade desatualizado em recargas do mesmo dia).
5. **Bug de variável em `edi.prg` (`frsaid->stipdoc` em vez do tipo de documento da devolução)**: embora
   o efeito prático pareça neutro (as duas ramificações fazem a mesma coisa), validar se em algum cenário
   histórico `frsaid->stipdoc` continha um valor que mudaria o resultado — e se a condição pretendida
   (excluir `"RR"` e `"RU"` do decremento de `EQTEVF`) está de fato sendo aplicada corretamente hoje.
6. **Semântica exata de `GOC`**: tratado aqui como "flag mestre de participação no cálculo automático de
   reposição", por uso consistente em três arquivos, mas a sigla nunca é expandida em nenhum comentário
   lido. Confirmar nomenclatura oficial com o time de supply antes de nomear o campo/flag equivalente em
   Java.
7. **Regra "estoque mínimo fixo" (`GEST_MIN`) vs. "cálculo por dias de venda" (`GDAY`/`GDIASVENDA`)**: o
   código de cálculo (`edifat.prg`) trata os dois como um **máximo** (usa o maior); a tela de consulta
   (`cm_most_estoq.prg`) e a tela de manutenção (`gan_467.prg`) dão a entender, pela forma como exibem os
   campos, um **OU exclusivo** (se `GEST_MIN` preenchido, ignora o cálculo por dias). Validar com supply
   qual das duas leituras é a intenção de negócio correta e ajustar a UI/documentação de um dos dois
   lados.
8. **Bloqueio automático de produto (`MAT.MBLOQPE`) e atualização de prazo de entrega prometido ao
   cliente (`JCOMP.PDTPREV`) direto do arquivo do fornecedor**, sem qualquer revisão humana
   (`ediimp.prg:415-435`): confirmar se isso é aceitável no sistema novo ou se deveria virar uma sugestão
   sujeita a aprovação, dado o impacto direto em pedidos de clientes já confirmados.
9. **Expurgo de `EDIDISP` exige as duas datas antigas simultaneamente** (`DDTVAL<hoje-30 E DDTNEG<hoje-30`,
   `ediimp.prg:206`) — confirmar se isso é proposital (evita apagar um registro com negociação futura
   mesmo que a "validade" técnica tenha expirado) ou deveria ser "OU", o que mudaria o volume de dados
   retidos na tabela.
10. **Tratamento especial do CD "6V" (Extrema/"Just in Time")** espalhado como `IF ffir=="6V"`/`IF
    editot->efil="6V"` em múltiplos pontos de `edi.prg` e `edifat.prg` — confirmar com o time de logística
    se essa regra ainda é necessária hoje (CD ainda ativo com esse regime) antes de decidir se vira uma
    regra genérica parametrizável ou um caso especial documentado explicitamente na reescrita.
