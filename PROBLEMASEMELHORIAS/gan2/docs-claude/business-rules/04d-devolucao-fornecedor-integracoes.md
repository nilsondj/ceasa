# Fase 2 — Regras de Negócio: Devolução a Fornecedor e Integrações (SAP/BI/WMS/Regime Especial) no Fluxo de Trocas

> Reconstrução funcional a partir da leitura direta do corpo das funções (não apenas grep de campos)
> em `sapgercont.prg` (1.677 linhas, lido na íntegra — todas as 19 rotinas), das seções de
> `lib_bi.prg` (17.696 linhas) que referenciam `ftrocas`/`frsdv`/`edevprod`/`fdevfor` (a função
> `bi_trocas`, `lib_bi.prg:3769-4774`, concentra 377 das 417 ocorrências e foi lida quase
> integralmente; as ~40 ocorrências restantes, espalhadas em `bi_vendas2`, `relped_natend` e
> `VendaProdutos`, foram lidas em contexto pontual), das seções de `libregime.prg` e `lib_wms.prg`
> filtradas pelos mesmos termos, e de uma investigação adicional (fora do grep original, mas
> necessária para fechar o fluxo) em `gan_1.prg`, `gan_2.prg` e `ganlib1.prg`, onde vive a real
> lógica de **devolução a fornecedor** (tabelas `PDEVCOMP`/`PDEVCOMPITENS`/`PDEVOBS`/`PDEVFOR` →
> `FDEVFOR`), que o grep em `sapgercont.prg`/`lib_bi.prg`/`libregime.prg`/`lib_wms.prg` não encontrou
> (ver seção "Achado negativo" abaixo). `gan_23f.prg`, `gan_467.prg`, `gan_467_old.prg` foram
> checados e **não têm relação com devolução a fornecedor** (ver seção final). `ganlib2.prg` a
> `ganlib6.prg` não foram lidos por completo; apenas as funções `contabiliza`, `cont_tp`, `cont_chk`
> (`ganlib2.prg`) e `NF_OUTRAS` (`ganlib1.prg:59027`, função-motor de ~13.000 linhas chamada pela
> tela de emissão de "Outras Saídas") foram lidas em profundidade por estarem diretamente na cadeia
> de chamada dos arquivos do escopo.
> Toda regra cita `arquivo.prg:linha` ou nome de função. **[INFERÊNCIA]** marca dedução sem
> confirmação explícita no código. **[VALIDAR]** marca pontos que precisam de confirmação humana
> antes de virar código Java.

---

## Achado negativo importante: `sapgercont.prg`, `lib_bi.prg`, `libregime.prg` e `lib_wms.prg` quase não tocam em devolução a fornecedor

Um grep exaustivo por `ftrocas|frsdv|edevprod|fdevfor` nos quatro arquivos do escopo mostra que
**nenhum deles referencia `fdevfor` diretamente**, e apenas `sapgercont.prg` referencia `ftrocas_orm`
(um único ponto, ver seção SAP). Isso significa que:

- O fluxo real de "devolução a fornecedor" (tabelas `PDEVCOMP`, `PDEVCOMPITENS`, `PDEVOBS`,
  `PDEVFOR` → `FDEVFOR`) **não passa pela integração SAP de `sapgercont.prg`** como rotina
  dedicada — ele usa a contabilização genérica de "Nota Fiscal de Saída" (`contabiliza("S", chave)`,
  a mesma rotina usada para qualquer NF de venda), disparada automaticamente na emissão da nota
  (`gan_1.prg:15600`, `ganlib1.prg` dentro de `NF_OUTRAS`) e reprocessável manualmente pela opção
  genérica "1 - Nota Fiscal de Saída" do menu de `sapgercont.prg` (`sapgercont.prg:144-222`,
  `cont_nota("S")`).
- `FDEVFOR`/`PDEVFOR`/`PDEVCOMP` **não são lidas nem gravadas por `lib_bi.prg`** — a extração de BI
  (ClickView) para trocas/devoluções (`bi_trocas()`) cobre exclusivamente o domínio de
  **devolução do cliente** (`FTROCAS`/`FTROCAS_CP`/`FRSDV`). O relatório "T1 — Devolução ao
  Fornecedor" alimentado por `FDEVFOR` parece ser consumido por outra ferramenta de relatório fora
  do pipeline GAN→BI aqui investigado — **[VALIDAR]** com a área de negócio/BI qual sistema lê
  `FDEVFOR` hoje.
- `lib_wms.prg` **não tem nenhuma rotina de envio de mensagem WMS para devolução a fornecedor.**
  Toda a integração WMS de trocas (`wms_gera_checklist`, `WMS_Ler_Retorno_Ficha`) é exclusiva do
  fluxo de devolução **do cliente** (`FTROCAS`), chamada a partir de `trocas.prg`. O tipo de
  mensagem WMS ("InvoiceType") já prevê um código `"FOR"` para devolução a fornecedor
  (`lib_wms.prg:9303`, comentário), mas **nenhuma rotina do código-fonte grepado monta uma mensagem
  com esse tipo** — ou seja, a movimentação física de saída de mercadoria para o fornecedor não
  parece ser comunicada ao WMS pelo GAN. **[VALIDAR]**: confirmar com o time de logística se essa
  expedição é hoje 100% manual/fora do sistema ou se existe outra rotina (não encontrada neste
  levantamento) que a dispara.
- `libregime.prg` tem duas funções que mexem em `EDEVPROD` (`cFilEDevProd`/`GravaFilDevProd`), mas
  `EDEVPROD` é a fila de pendência de entrada de **devolução do cliente** (já documentada em
  `data-model/03-trocas-devolucoes-garantias.md`), não a de fornecedor. Nenhuma função de
  `libregime.prg` referencia `FDEVFOR`/`PDEVFOR`/`PDEVCOMP`.

A lógica de negócio real de "devolução a fornecedor" está em `gan_1.prg` (dentro da função gigante
`frete_separado`, `gan_1.prg:17388-32076`, ~15.000 linhas — a tela de emissão de NF de "Outras
Saídas"), em `gan_2.prg` (funções `consulta_Pedido_devolucao_Compra` e
`Detalhes_Pedido_devolucao_compras`) e em `ganlib1.prg` (função `NF_OUTRAS`, `ganlib1.prg:59027`,
o motor de cálculo fiscal/gravação compartilhado por várias telas de emissão de NF). As seções
abaixo documentam esse fluxo, mesmo estando fora dos quatro arquivos originalmente indicados, porque
sem ele a pergunta central do escopo ("fluxo de devolução a fornecedor") ficaria sem resposta.

---

## Visão geral: dois sub-fluxos de devolução a fornecedor

O GAN oferece **dois modos operacionais** para devolver mercadoria ao fornecedor original, ambos
disparados a partir da mesma tela de emissão de "Outras Saídas" (função `frete_separado` em
`gan_1.prg`, que delega o cálculo fiscal e a gravação a `NF_OUTRAS()` em `ganlib1.prg:59027`), e
diferenciados por um único flag booleano, `lPed_dev_compra` (parâmetro de `NF_OUTRAS`,
`ganlib1.prg:59027`, item 34 da lista de parâmetros):

### Modo A — Emissão direta (`lPed_dev_compra = .F.`)
A Nota Fiscal de devolução é emitida imediatamente (grava `FRSAID` na hora) e a linha de relatório é
gravada **diretamente em `FDEVFOR`** (`gan_1.prg:30089-30109`):
```
fdevfor->( DbAppend() )
fdevfor->filial     := ffir
fdevfor->nf_compra  := nNF_nfc
fdevfor->fornecedor := scadger->rcod
fdevfor->razsocial  := scadger->rnom
fdevfor->codpro     := cCodProAux
fdevfor->descrprod  := mat->mdesc
fdevfor->vr_unit    := av5[nI_Aux]
fdevfor->qtd_fat    := nQtdFat
fdevfor->qtd_ent    := nQtdEnt
fdevfor->qtd_dev    := av[nI_Aux]
fdevfor->qtd_falta  := if(avMotivo[nI_Aux]=10,av[nI_Aux],0)
fdevfor->qtd_avaria := if(avMotivo[nI_Aux]#10,av[nI_Aux],0)
fdevfor->motivo     := nMotivo
fdevfor->tipo_dev   := "P"
fdevfor->data_dev   := date()
fdevfor->nf_devol   := frsaid->snumdoc
fdevfor->serie      := frsaid->sserie
fdevfor->tipo_nfdev := frsaid->stipdoc
```
Fonte: `gan_1.prg:30039-30136` (bloco condicionado a
`at(c1,"DC DG 6D") > 0 .and. if(c1="6D",_rua="X",_rua="A")`).

### Modo B — Pedido de Devolução de Compra / "PDC" (`lPed_dev_compra = .T.`)
Em vez de emitir a NF na hora, o sistema cria um **pedido pendente** (`PDEVCOMP`), acumula os itens
em `PDEVCOMPITENS` e grava a linha de relatório em `PDEVFOR` (uma tabela de *staging* intermediária,
não em `FDEVFOR`):
```
pdevfor->( DbAppend() )
pdevfor->filial     := ffir
... (mesmos campos do Modo A) ...
pdevfor->peddev     := pdevcomp->snumdoc     // vínculo com o cabeçalho do pedido
pdevfor->tipo_dev   := pdevcomp->stipdoc
```
Fonte: `gan_1.prg:30111-30129`. O cabeçalho `PDEVCOMP` em si é criado dentro de `NF_OUTRAS`
(`ganlib1.prg:63347-63418`, `pdevcomp->(ADD_REC(.T.))`), com campos espelhando os de uma NF normal
(`SEMP`, `SFIL`, `STIPDOC`, `SNUMDOC`, `SDTDOC`, `SCLI` = código do fornecedor, `SMERC`, `SIPI`,
`SFRET`, `SPED`, `STAB`, `SCPGTO`, `SICM`/`SSTICM`/`SBCICM`/`SSTBCICM`, `SDESPSRV`, `SCHAVEDOC` — este
último usado para encadear um documento "DR" a um "DG" subsequente, ver abaixo). O pedido fica então
disponível para revisão posterior via as telas de `gan_2.prg`:

- **`consulta_Pedido_devolucao_Compra()`** (`gan_2.prg:14813-14954`) — tela de busca por filial
  (obrigatória), fornecedor, data e faixa de pedido; roda `SELECT * FROM PDEVCOMP WHERE SFIL=?
  [AND SDTDOC BETWEEN ? AND ?] [AND SCLI=?] [AND SNUMDOC BETWEEN ? AND ?]` e lista os pedidos
  pendentes em formato "PEDIDO FL FORNECEDOR ... VALOR PRODUTOS EMISSAO".
- **`Detalhes_Pedido_devolucao_compras(cChavePED_no_Gan, ...)`** (`gan_2.prg:14958-15825`, ~870
  linhas) — tela de detalhe com três ações disponíveis ao operador:
  1. **`ESC` → Emitir a NF** ("Confirma a Impressão da Nota Fiscal ?"): gera de fato o `frsaid`,
     transfere `PDEVOBS`→`frsobs`, fecha/atualiza fichas técnicas em `EATEC`/`EATEC_R` vinculadas
     (ver seção própria abaixo), **copia `PDEVFOR` → `FDEVFOR`** linha a linha
     (`gan_2.prg:15528-15558`, o bloco citado no comentário "Alimenta o banco de dados para o
     relatório de devoluções ao fornecedor (T1)"), grava `EREDV`/`FNF_REF` (rastreabilidade da NF
     de origem), apaga o pedido de `PDEVCOMP`, verifica condição TP (`vernf_tp`), dispara
     `contabiliza("S", chave)` e `Gera_nfe("S", chave, ...)`.
  2. **`C` → Cancelar o pedido** ("Confirma Cancelamento do pedido de devolução de compra ?"):
     reverte reservas de número de série (`HEX_EST`/`HEX_CP`, ver abaixo), **apaga** (não estorna)
     as linhas de `PDEVFOR` vinculadas, apaga `PDEVOBS`, libera a reserva de estoque
     (`ESTOQ->BLOQ1`, `QLOC->LBLOQ1`, `ESTOQRES`) e apaga o cabeçalho `PDEVCOMP` e seus itens —
     alerta final: `"Pedido Cancelado !"`.
  3. **`P` → Gerar PDF** ("Confirma gerar PDF do Pedido devolução de compra ?"): chama
     `Imprime_Ped_Dev_Compras(cChavePED_no_Gan)` para emitir um PDF do pedido pendente (útil para
     conferência física antes de expedir), sem qualquer efeito contábil/fiscal.

**Regra de negócio central**: `PDEVFOR` só se torna `FDEVFOR` (e portanto só entra no relatório T1
e só recebe um número de NF real) no momento em que a NF é efetivamente emitida a partir da tela de
detalhe do pedido — antes disso a devolução é apenas uma intenção registrada, totalmente reversível
via cancelamento. Fonte: `gan_2.prg:15528-15608` (emissão) vs. `gan_2.prg:15717-15796`
(cancelamento).

---

## Domínio de tipos de documento (STIPDOC) usados na devolução a fornecedor

O tipo de documento fiscal (`STIPDOC`/`PDEVCOMP->STIPDOC`) é derivado de um código de movimento
interno de 2 letras (`c1`), escolhido pelo operador na tela de venda/devolução, via um De-Para
explícito em `gan_2.prg:12776-12799` (dentro do bloco de montagem dos parâmetros de `NF_OUTRAS`):

| Código interno (`c1`) | STIPDOC gerado | Significado |
|---|---|---|
| `CM` ou `C0` | `DC` | Devolução de Compra |
| `CG` | `DR` | Devolução (variante — ver encadeamento DR→DG abaixo) [INFERÊNCIA no significado exato] |
| `6C` | `6D` | Devolução — Armazém Extrema/CD (`gan_1.prg:30039`, condicionada a `_rua="X"`) |

Adicionalmente, o comentário de negócio em `gan_1.prg:15463` e `gan_1.prg:29917` (função
`GeraLogAT`, ao encerrar a ficha técnica de assistência vinculada) classifica o **motivo do
movimento de saída** em três categorias:
- `STIPDOC = "TA"` → **20 = Troca em Garantia**
- `STIPDOC = "OS"` → **23 = Outras Saídas**
- qualquer outro (inclui `DC`/`DG`/`D9`/`D0`/`G0`) → **15 = Devolução de compra**

O bloco de reversão de `HEX_EST` (rastreamento serializado) no cancelamento do pedido usa a mesma
lista estendida `"DC_6D_DG_TA_D9_OS_D0_G0_"` (`gan_1.prg:30145`) para decidir se deve atualizar a
ficha técnica — ou seja, o sistema trata `DC`, `DG`, `D9`, `D0`, `G0`, `6D`, `TA` e `OS` como a
mesma "família" de saídas para fornecedor/assistência técnica.

**Encadeamento `DR` → `DG`**: ao emitir a NF de um pedido `STIPDOC == "DG"`, o sistema primeiro
verifica se existe um pedido `STIPDOC == "DR"` antecedente e cobrado (`pdevcomp->sChaveDoc`
apontando para a chave do `DR`); se o `DR` ainda não tiver sido "confirmado" (`sChaveDoc <> 'OK'`),
a emissão do `DG` é bloqueada com o alerta **"A NF DG do pedido &lt;chave&gt; ainda não foi
emitida !"**; se o `DG` não tiver nenhum `DR` vinculado, o alerta é **"O Pedido DR ainda nao foi
emitido !"** (`gan_2.prg:15129-15143`). **[INFERÊNCIA]**: isso sugere um fluxo de duas etapas — um
documento "DR" (provavelmente "Devolução com Retenção"/pré-remessa) que precisa ser confirmado antes
que o "DG" (documento definitivo, talvez "Devolução Garantida"/nota complementar) possa ser emitido
— mas os nomes completos de `DR`/`DG` não foram encontrados no código; **[VALIDAR]** com a área
fiscal o significado exato desses dois códigos e a regra de negócio por trás do encadeamento.

---

## Campos de `PDEVFOR`/`FDEVFOR` confirmados (não mais `[INFERÊNCIA]`)

A Fase 1 (`data-model/03-trocas-devolucoes-garantias.md`, tabela `FDEVFOR`) havia marcado todos os
campos de `FDEVFOR` como `[INFERÊNCIA]` por falta de DDL. A leitura do corpo de `NF_OUTRAS`/
`frete_separado` confirma, por atribuição direta de código, que `PDEVFOR` e `FDEVFOR` têm
**exatamente a mesma estrutura de campos**, exceto que `PDEVFOR` tem um campo adicional
`PEDDEV` (número do pedido `PDEVCOMP` ao qual a linha pertence — não existe em `FDEVFOR`, pois lá a
linha já está definitivamente ligada a uma NF via `NF_DEVOL`/`SERIE`/`TIPO_NFDEV`):

| Campo | Origem/regra confirmada | Fonte |
|---|---|---|
| `FILIAL` | filial do emitente (`ffir`) | `gan_1.prg:30091,30112` |
| `NF_COMPRA` | número da NF de compra original vinculada (`nNF_nfc`) | `gan_1.prg:30092,30113` |
| `FORNECEDOR` / `RAZSOCIAL` | código/nome do fornecedor (`scadger->rcod/rnom`) | `gan_1.prg:30093-30094` |
| `CODPRO` / `DESCRPROD` | produto devolvido | `gan_1.prg:30095-30096` |
| `VR_UNIT` | valor unitário do item na devolução (`av5[]`) | `gan_1.prg:30097` |
| `QTD_FAT` | quantidade faturada na compra original (consulta a `ERECOMP` pela chave `reemp/refil/redocint/recod`) | `gan_1.prg:30057-30082` |
| `QTD_ENT` | `QTD_FAT - quantidade devolvida`, com piso 0 (`nQtdEnt`) | `gan_1.prg:30083-30086` |
| `QTD_DEV` | quantidade sendo devolvida agora (`av[]`) | `gan_1.prg:30100,30121` |
| `QTD_FALTA` | **= QTD_DEV somente se motivo = 10 ("Produto faltante"), senão 0** | `gan_1.prg:30101` |
| `QTD_AVARIA` | **= QTD_DEV para qualquer motivo diferente de 10** — ou seja, no nível deste relatório, "avaria" é a categoria residual de tudo que não é "falta" | `gan_1.prg:30102` |
| `MOTIVO` | código do motivo, com De-Para do "motivo do coletor": `avMotivo=11 → nMotivo=10`; `avMotivo=10 → nMotivo=0` (comentário: "O Motivo Produto faltante não existe no coletor") | `gan_1.prg:30048-30053` |
| `TIPO_DEV` | fixo `"P"` no Modo A (`gan_1.prg:30104`); no Modo B recebe `pdevcomp->stipdoc` (`gan_1.prg:30128`) — **inconsistência de semântica entre os dois modos**, ver observação abaixo |
| `DATA_DEV` | `date()` (data da gravação) | `gan_1.prg:30105,30126` |
| `NF_DEVOL` / `SERIE` / `TIPO_NFDEV` | número/série/tipo da NF de devolução recém-emitida (`frsaid->snumdoc/sserie/stipdoc`) — só preenchidos no Modo A e na confirmação do Modo B, nunca em `PDEVFOR` | `gan_1.prg:30106-30108`, `gan_2.prg:15551-15553` |
| `PEDDEV` (só em `PDEVFOR`) | número do pedido `PDEVCOMP.SNUMDOC` | `gan_1.prg:30127` |

**Observação/inconsistência [VALIDAR]**: no Modo A, `TIPO_DEV` recebe sempre o literal `"P"`; no
Modo B, `TIPO_DEV` recebe o `STIPDOC` do pedido (ex.: `"DC"`, `"DR"`). Não há evidência de que "P"
seja um valor do mesmo domínio que `"DC"/"DR"/"6D"` — pode ser um código à parte (ex.: "P" =
"Parcial"/"Produto") mantido por herança de uma versão anterior do relatório T1. Recomenda-se
confirmar com quem consome o relatório T1 hoje se esse campo é realmente interpretado de forma
consistente entre os dois modos.

---

## Efeitos colaterais da emissão/cancelamento da devolução a fornecedor

Independente do modo (A ou B), a emissão de uma NF de devolução a fornecedor (tipos
`DC`/`DG`/`D9`/`D0`/`G0`/`6D`/`TA`/`OS`) dispara os seguintes efeitos colaterais, todos revertidos
espelhadamente no cancelamento do pedido (Modo B):

1. **Ficha técnica de assistência (`EATEC`/`EATEC_R`)**: se o item devolvido passou por avaliação
   técnica (vínculo via `PDEVCOMP->SFICHATEC` ou via `PDEVFICHAT`), a ficha é encerrada
   (`ASTATUS := "6"`, "ficha tecnica encerrada") e movida/copiada para `EATEC_R` (histórico),
   registrando na observação (`ADEF4`) o número e data da NF de devolução. Um log de movimentação é
   gravado via `GeraLogAT(...)` com o código de movimento (20/23/15, ver domínio STIPDOC acima).
   Fonte: `gan_2.prg:15431-15523`, `gan_1.prg:29900-29926` (bloco equivalente do Modo A).
2. **Rastreamento serializado (`HEX_EST`/`HEX_CP` — "hexa"/IMEI)**: na emissão, os registros de
   `HEX_EST` vinculados ao pedido (`PDC = cChavePED_no_Gan`) recebem o número/data/série da NF de
   devolução (`ENFV`, `EDTNFV`, `ESERIE`), e o registro correspondente em `HEX_CP` é marcado como
   cancelado/baixado (`CCANC := .T.`, `CNFDC`/`CDTNFDC` preenchidos). No **cancelamento** do pedido,
   os mesmos campos são **zerados/limpos** (`EPED:=0`, `ETAB:=Space(2)`, `ENFV:=0`,
   `EDTNFV:=CtoD("")`, `ESERIE:=Space(2)`, `PDC:=Space(20)` em `HEX_EST`; `CCANC:=.F.`,
   `CNFDC:=0`, `CDTNFDC:=CtoD("")` em `HEX_CP`), liberando o item serializado de volta ao estoque
   disponível. Fonte: `gan_2.prg:15180-15206` (emissão) e `gan_2.prg:15615-15672` (cancelamento).
   Para pedidos com `STIPDOC $ "DC_6D_DR_"`, a mesma lógica é replicada sobre `HEX_TMP` no
   cancelamento (`gan_2.prg:15674-15715`).
3. **Rastreabilidade fiscal (`EREDV`/`FNF_REF`)**: ao emitir a NF, o sistema busca em `PDEVEREDV`
   (chave `EMP+FIL+DOCINT` do pedido de compra original) e grava um registro espelho em `EREDV`
   (ligando a NF de compra original à NF de devolução — `DVEMP/DVFIL/DVNUM/DVSERIE/DVDT/DVCOD/
   DVQTE/DVUNIT`), e chama `Grava_FNF_REF("S","E", ...)` para registrar a referência cruzada entre a
   NF de saída (devolução) e a NF de entrada original, incluindo a busca da chave de acesso NFe da
   nota de entrada original via `Busca_Chave_Acesso_NFE("E", ...)`. Fonte: `gan_2.prg:15560-15589`.
4. **Estoque/reserva**: na emissão, o item sai fisicamente do estoque (fluxo de saída padrão, fora
   do escopo deste documento). No **cancelamento** do pedido pendente, a reserva de estoque feita no
   momento da inclusão do item no pedido é revertida: `ESTOQ->BLOQ1` e `QLOC->LBLOQ1` são
   decrementados (com piso 0) e as linhas de `ESTOQRES` da sessão `"PDC_" + emp+fil+numdoc` são
   apagadas. Fonte: `gan_2.prg:15751-15784`.
5. **Contabilização e NFe**: apenas na emissão efetiva (não no Modo B pendente, nem no cancelamento)
   — `PREENCHE_CST_PIS_COFINS(chave)`, `contabiliza("S", chave)` e `Gera_nfe("S", chave,
   nTPNFE_SAIDA)`. Fonte: `gan_2.prg:15598-15603`.

---

## Integração com SAP (`sapgercont.prg`)

`sapgercont.prg` é o **menu de reprocessamento manual** das rotinas de exportação de arquivo texto
de contabilização para o SAP — todas as opções chamam a função central `contabiliza(vTipo, vChave,
...)` (definida em `ganlib2.prg:23734`), que roteia para uma sub-rotina conforme `vTipo` e grava um
arquivo texto (`.ger`→`.txt`/`.err`) num diretório fixo (`GETCPATHTRAB()+"r3/..."`). Como já
observado, **nenhuma opção do menu é dedicada a devolução a fornecedor**; a nota de devolução a
fornecedor é contabilizada pelo caminho genérico de "Nota Fiscal de Saída". As opções do menu com
relação direta ou indireta ao domínio de trocas/devoluções (do **cliente**, majoritariamente) são:

- **`cont_nota(pTipo)`** (`sapgercont.prg:144-222`) — opções 1/2 do menu ("Nota Fiscal de Saída"/
  "Entrada"). Pede `Emp.Fil.Nota.Serie` (saída) ou `Emp.Fil.Remito` (entrada), bloqueia filiais
  Amazon FBA (`ExisteFilialFBA`, alerta implícito via `myalert("Operacao nao permitida para filiais
  Amazon")`), localiza a NF em `FRSAID`/`ERENT` e chama `contabiliza(pTipo, cChave, .t.,,,.t.)`. Para
  entrada (`pTipo="E"`), se a nota tiver frete com ST (`ST_FRET_NF>0`), também contabiliza o tipo
  `"SS"` (Complemento de ST de Frete); e se a nota de entrada estiver vinculada a uma `FNFS2`
  ("processo novo" de NF de simples remessa/retorno), contabiliza adicionalmente o tipo `"60"`
  (Nota Fiscal de Devolução) — **este é o único elo indireto entre `sapgercont.prg` e o processo de
  devolução com coleta (`FTROCAS_ORM.RNFS2`), ainda que restrito à contabilização de NF de entrada em
  geral.** Alertas: `"NF nao encontrada!"`, `"Arquivo gerado com sucesso!"`.
- **`cont_orm()`** (`sapgercont.prg:906-966`) — opção 19 do menu ("ORM - Condição TP"), **única
  função de `sapgercont.prg` que referencia `ftrocas_orm` diretamente**. Pede o número da ORM (6
  dígitos), localiza em `FTROCAS_ORM` (order 1, `REMP+RORM`), valida que não está cancelada
  (`!ftrocas_orm->rcanc`) e que tem uma chave de NF "TP" vinculada (`rkeynf_tp`), zera manualmente os
  flags de contabilização (`RFLAGCTB`/`RFLAGCTBCL := ""`) para forçar reprocessamento, e chama
  `contabiliza("H", chave)` seguido de `contabiliza("J", chave)` — respectivamente "Contabilização
  Condição TP - Transação Pendente (Liquidação ORM)" e "(Liquidação Cliente)" (comentários em
  `ganlib2.prg:23868-23871`). Alertas literais: `"Chave TP da ORM nao encontrada na tabela!"`,
  `"ORM esta cancelada!"`, `"ORM nao encontrada na tabela!"`, `"Arquivo gerado com sucesso!"`,
  `"Arquivo nao pode ser gerado, verifique!"`.
- **`cont_baixadv()`** (`sapgercont.prg:631-714`) — opção 13 ("Baixa automática VM x DV"). Recebe a
  NF de **venda** (`VM`), localiza a NF de devolução vinculada via `frsaid->snfentr` (encadeada a
  `ERENT` pela chave `cFilNfEntr(sfil)+snfentr+sserie_dv`), e chama `contabiliza("L", chaveVenda,
  ...)` (Liquidação de Venda) seguida de `contabiliza("M", chaveERENT, ...)` (Liquidação de
  Devolução). É o reprocessamento manual da baixa cruzada entre a nota de venda e a nota de
  devolução do cliente que a compensou no caixa. Alertas: `"NF de venda nao encontrada!"`,
  `"Nao encontrado a Nota de Saida ..."`, `"Falha ao gerar contabilizacao da Nota!"`,
  `"Nao foi encontrado a Nota de Entrada ...!"`, `"Falha ao gerar contabilizacao da devolucao!"`,
  `"Nao consegui localizar a DV ..."`.
- **`cont_lqe()`** (`sapgercont.prg:798-903`) — opção 16 ("LQE-Liquidação nota de entrada"). Recebe
  um remito (`ERENT`), zera `tflagctblq`, busca em `TLOJMOV`/`ATLOJMOV` (movimento de caixa) a
  filial/data/transação de uma baixa tipo `'DV'` vinculada, e chama `contabiliza("M", chave, ...)`
  (Liquidação de Devolução) — reprocessamento manual da liquidação financeira de uma nota de entrada
  de devolução do cliente.

### Sub-rotinas de `contabiliza()` (`ganlib2.prg`) relevantes ao domínio de trocas

Embora fora do escopo primário (`ganlib2.prg` não estava na lista de arquivos deste levantamento),
foi necessário ler o corpo de `contabiliza()` e das sub-rotinas que ela despacha para entender o que
de fato é sincronizado com o SAP quando o menu de `sapgercont.prg` é acionado:

- **`cont_tp(pChave, pFile, pTipo, ...)`** (`ganlib2.prg:39912-40205`) — implementa os tipos `"H"`
  (`pTipo="O"`) e `"J"` (`pTipo="C"`). Soma o valor dos itens da ORM (`FTROCAS_OCP.RVALOR*RQUANT`),
  localiza a ficha de troca (`FTROCAS`, order 2, `REMP+RFICH`) e usa `FTROCAS.RCT_VR` (valor de
  crédito da troca) para achar, dentre os itens de `FTROCAS_CP` com `CDVTIP` num conjunto de tipos
  configurável (`regua("_notadevcredito")`), a nota de entrada (`ERENT`) cujo valor de mercadoria
  bate com o valor calculado, ou cujo `TFOR` é o cliente da ORM. Gera três/quatro lançamentos via
  `ger_lctopa(...)` (registro tipo 1/3/4 — cabeçalho, conta de baixa e referência da partida em
  aberto a baixar) e, se bem-sucedido, marca `FTROCAS_ORM.RFLAGCTB`/`RFLAGCTBCL := "1"`. Mensagens de
  log (gravadas em `oLog:aFileLog`, não em alerta de tela): `"ORM nao localizada - Chave ..."`,
  `"ORM cancelada - Chave ..."`, `"Cond.TP-ORM ja' contabilizada ! ..."`,
  `"Check List nao localizado : ..."`.
- **`cont_chk(pChave, pFile, pTipo, ...)`** (`ganlib2.prg:24896` em diante) — implementa os tipos
  `"F"`/`"K"` ("Despesas/Taxas Checklist", disparada na emissão da NF de devolução ou da ORM,
  respectivamente). Rateia o valor de despesa (`FTROCAS.RCT_VR`) proporcionalmente entre os itens da
  ficha (`FTROCAS_CP`), usando o valor total da NF de devolução (`ERENT.TMERC`) como base do rateio.
  Mensagens de log: `"... - Ficha checklist nao encontrada !"`, `"...- Checklist ja foi
  contabilizado !"`.
- **`cont_dev(...)`** (`ganlib2.prg:44386` em diante) — implementa os tipos `"L"/"CL"/"CP"/"M"/"4"/
  "QV"/"QC"` (várias variantes de "Liquidação de Venda"/"Liquidação de Devolução", incluindo crédito
  de cancelamento, crédito parcial, Trade-In, voucher buyback e NF de compra de usado). Não lida
  diretamente com `FTROCAS`, apenas com `FRSAID`/`ERENT`/movimento de caixa — não foi lida em
  profundidade por estar fora do escopo central (devolução do cliente já coberta em outro
  levantamento de `trocas.prg`).
- **`cont_nfS2(...)`** (`ganlib2.prg:29059` em diante) — implementa o tipo `"60"` ("Nota Fiscal de
  Devolução", a NF "S2" de simples remessa/retorno que acompanha a coleta, citada em
  `data-model/03-trocas-devolucoes-garantias.md` como `FTROCAS_ORM.RNFS2`). Não lida em profundidade
  (fora do escopo).

---

## Integração com BI (`lib_bi.prg`)

### `bi_trocas(pPathExp, pFileExp, pTipoExp)` — `lib_bi.prg:3769-4774`

Função central de exportação de trocas/devoluções **do cliente** para o BI ClickView. Roda de forma
incremental: identifica a última data de alteração já exportada (`MAX(DATA_ALTER)` de `FTROCAS_BI`
via SQL, ou `DbGoBottom()` no modo DBF legado — `lib_bi.prg:3877-3898`) e processa apenas fichas de
troca **finalizadas** (`RFLAG = "F"`) dos tipos `RTIP IN ('C','D','T')` (Cancelamento/Devolução/
Troca) alteradas desde então, até o dia anterior (`Date()-1`). Para cada linha de item
(`FTROCAS`+`FTROCAS_CP`), grava/atualiza (upsert por `NUM_FICHA+PRODUTO`) uma linha em `FTROCAS_BI`
e outra em `FTROCAS_COMP` (tabela companheira com ~25 colunas adicionais). Principais regras de
negócio observadas no preenchimento:

- **Resolução da data/número da devolução** (`ftrocas_bi->nf_dev`/`data_dev`,
  `lib_bi.prg:4029-4068`): tenta primeiro `FRSAID.SNFENTR` (a NF de entrada/remito vinculada
  diretamente à venda); se vazio, cai para `psq_dvparc(...)` (`ganlib1.prg:78278`), que varre
  **`FRSDV`** (devoluções parciais) filtrando por cliente e por código de produto compatível, e
  decrementa `nQteDevol` até achar o registro cujo saldo cobre a quantidade — só então localiza a
  `ERENT` correspondente pela chave `emp+fil+dvnum+dvserie[+cli]`. Isso confirma, em código real, a
  regra descrita na Fase 1 de que `FRSDV` é o **mecanismo de fallback** para achar a devolução
  quando não há vínculo direto `FRSAID→ERENT`.
- **Motivo/triagem/responsável**: cruza `FTROCAS.RMOTIVO` com `FTROCAS_MT` (descrição do motivo);
  para motivo `= 8` ("troca por defeito funcional"), se a classificação de triagem pós-avaliação
  (`EATEC`/`EATEC_R`.`ACLASS_TRI`) for diferente de `"00"`, `"01"` ou `"13"` (ou seja, a triagem NÃO
  confirmou DOA — *Dead On Arrival*), o campo `RESP_QPTRI` ("responsável quem paga — triagem") é
  preenchido com `"Aprovador do checklist : " + ftrocas->raprov` — ou seja, quando a triagem técnica
  desautoriza o motivo original de defeito de fábrica, o custo passa a ser atribuído ao aprovador
  que liberou a ficha, não ao fabricante. Fonte: `lib_bi.prg:4160-4169`.
- **Classificação CD vs. Loja** (`ftrocas_comp->TIPFILEXP`/`TIPFILDEV`): usa a lista de CDs
  (`CD_EDI`) e exclui explicitamente as filiais `"67"`/`"62"` dessa classificação mesmo estando na
  lista — `lib_bi.prg:4240-4241`, sem explicação textual do porquê (**[VALIDAR]**).
- **Reclassificação de `TIPO_DEV`** (`lib_bi.prg:4278-4299`): traduz o texto de
  `ftrocas_bi->tipo` (descrição por extenso do `RTIP_TROCA`) para uma categoria operacional
  simplificada de 4 valores (`'CD - Devolucao troca coleta'`, `'Loja - Devolucao Apos retirada'`,
  `'Loja - Devolucao no Ato da Venda'`, `'CD - Mercadoria Nao Expedida'`, `'CD - Devolucao no Ato'`)
  usada para dashboards operacionais de logística reversa.
- **Exportação final**: os dados acumulados em `FTROCAS_BI`/`FTROCAS_COMP` são filtrados por
  `DATA_DEV >= 01/01/(ano atual - 4)` (janela de 4 anos) e exportados como arquivos `xtrocas`/
  `tmptroc2`, copiados por `myrun("cp ...")` para o share de rede `/home4/samba/mkt/` (produção) ou
  `/home4/samba/mkt/teste/` (homologação) — esse é o ponto de entrega para o processo externo de
  ETL/DataStage que alimenta o ClickView. Uma cópia adicional (`cogtroca.dbf`) é gerada para outro
  consumidor legado. Fonte: `lib_bi.prg:4700-4756`.

### Outros usos de `FTROCAS`/`FRSDV` em `lib_bi.prg` (uso secundário, não exportação dedicada)

- **`relped_natend(...)`** (`lib_bi.prg:8138-10209`, relatório "Atraso Zero" de pedidos não
  atendidos no prazo): o "Item 3" do relatório (`lib_bi.prg:8752-8912`) trata **devolução no ato da
  entrega** (`FTROCAS` finalizada, `RTIP_TROCA` implicitamente 7) como um sinal de falha de entrega
  no prazo — soma essas fichas ao relatório de pendências junto com o motivo/responsável
  (`RetCanal`/`FTROCAS_MT`) e o status do XML da NFe (`FR_NFE.STATUS`, mapeado para textos como
  "AGUARDANDO RETORNO", "AUTORIZADA", "REJEITADA", "DENEGADA", "CANCELADA", "INUTILIZADA",
  "CONTINGENCIA", "PEND. CAPTURA IMEI"). Não é uma exportação de BI por si, mas alimenta
  `Incluir_relpend(...)` para um e-mail/relatório operacional de logística.
- **`VendaProdutos` (procedure, `lib_bi.prg:13299-13998`)** — extração CSV de vendas para o time
  comercial/SERCON; usa `FRSDV` apenas para preencher duas colunas do CSV, "Qtde Devolvida" e
  "Devolvido?" (`lib_bi.prg:13391` do cabeçalho CSV), um indicador simples de devolução por linha de
  venda, sem lógica adicional de negócio.
- **`bi_vendas2`** (`lib_bi.prg:6639-8114`) apenas abre a tabela `ftrocas` (`tb("ftrocas")`,
  `lib_bi.prg:6764`) para uma integração de outro subsistema (SCP), mas **não referencia nenhum
  campo `ftrocas->` dentro do intervalo da função** — abertura de tabela sem uso aparente dentro do
  trecho lido; **[INFERÊNCIA]**: provavelmente usada por uma função auxiliar chamada de dentro de
  `bi_vendas2` mas não identificada neste levantamento.

---

## Integração com WMS (`lib_wms.prg`)

Toda a integração WMS relacionada a trocas cobre exclusivamente a **conferência física de devolução
do cliente** ("checklist" de itens devolvidos que chegam ao CD/loja para conferência), via fila de
mensagens (IBM MQ). Não há qualquer rotina de integração WMS para devolução a fornecedor neste
arquivo.

- **`wms_gera_checklist(nFicha, avitens, avqte)`** (`lib_wms.prg:9236-9498`, projeto "RFS 1567 -
  WMS/WIS") — dispara, para uma ficha de troca (`FTROCAS`) de uma filial habilitada para WMS
  (`Regua("_WMSSAPFIL")`, checado por `EhFilialWMS()`, `lib_wms.prg:9075-9080`), uma mensagem para a
  fila MQ (`WCS_sendinvoice`) contendo um cabeçalho `"[SDH]"` (dados da NF/cliente) e um bloco
  `"[SDD]"` por item (produto, quantidade, número de série se aplicável), com `InvoiceType` fixo
  `"DEV"` (o comentário no próprio layout, `lib_wms.prg:9303`, documenta que o mesmo protocolo
  também suporta `"FOR"`=Fornecedor, `"TRF"`=Transferência, `"CDK"`=Cross Docking, `"TRL"`=
  Transferência entre Lojas — mas nenhuma chamada com `"FOR"` foi encontrada no código-fonte
  grepado). Em paralelo, grava um espelho da mesma mensagem na tabela de staging Oracle
  `INTERF04GANESB` (dentro de uma transação `BeginTransaction(2)`/`EndTransaction(2)`). Ao final,
  grava um registro de acompanhamento em `ACOMPMOVWMS` (`STATUS="ENVIO OK"` em caso de sucesso, ou
  `"ENVIO ERR"` + um registro de erro em `ACOMPERRMOVWMS` com código fixo `"901"` e a mensagem
  literal **"Falha no envio da Mensagem ao WMS"** em caso de falha). Alerta de tela:
  `"Integracao com WMS realizada com sucesso !!"` / `"Falha no envio da Mensagem ao WMS"`.
- **`WMS_Ler_Retorno_Ficha(nFicha, aHexas, aDanif, aHexFalt, cNf)`** (`lib_wms.prg:9087-9221`) — lê
  de volta o resultado da conferência física feita pelo WMS, a partir das tabelas de staging
  `INTERF03ESBGAN`/`INTERF03ESBGAN_DET` (populadas por um processo externo — provavelmente um ESB —
  a partir da resposta do WIS), retornando por item: EAN, quantidade original vs. recebida+avariada,
  número de série, motivo, quantidade avariada, tipo de documento e **rua de entrada** (`"Q"` =
  quarentena/avaria, `"D"` = defeito, `"A"` = aceito sem avaria). Também resolve "conjuntos" de
  produtos (kits) via `INTERF04GANESB.CONJUNTOPROD`/`WMS_ListaItensConj`, replicando o item pai para
  todos os componentes do conjunto quando aplicável. Alerta: `"Nao foi encontrada ficha conferida
  pelo WMS"`.
  **Achado relevante — código morto/desativado**: o bloco que gravaria o resultado da conferência de
  volta em `FTROCAS` (`RD_RUA`, `RTF_DEF`, `RAV_DEF`, `RAV_AVARIA`, `RAV_LACRE`, `RAV_COMPL`,
  `RAV_EMBAL`, `RCONFERIDO`) está **inteiramente comentado** (`lib_wms.prg:9172-9206`), com a nota
  "Projeto Oracle - Cleber La Luna - 20-07-2020". Isso confirma, com evidência direta de código, a
  semântica dos campos `RAV_*`/`RD_RUA` de `FTROCAS` que a Fase 1 havia marcado como
  `[INFERÊNCIA]` (rua `"Q"`→avaria confirmada, `"D"`→defeito, `"A"`→ok/sem avaria), mas também mostra
  que **esse write-back específico está desligado desde a migração para Oracle** — os valores de
  classificação continuam sendo calculados em memória (array `aRetNF[i,6]`) e usados pela função
  chamadora (`TR_LerArquivoColetor`, ver abaixo), mas não parecem mais ser persistidos de volta em
  `FTROCAS` por este caminho específico. **[VALIDAR]**: confirmar se essa gravação foi movida para
  outro lugar do código (não localizado neste levantamento) ou se é de fato uma lacuna funcional
  desde 2020.
- **`TR_LerArquivoColetor(cFilial, nNf, aItens, aQte, lCapturaNSerie)`** (`trocas.prg:20739-20930`,
  função chamadora de ambas as rotinas acima) — decide a fonte da conferência: se a filial da ficha
  está na lista WMS (`_WMSSAPFIL`), usa `WMS_Ler_Retorno_Ficha`; senão, usa o arquivo plano do
  coletor de código de barras (`LerArquivoColetor`). Valida divergência entre quantidade
  esperada/recebida por item (`aNFcp[i,3] <> aNFcp[i,4]`) e, se estiver capturando número de série,
  se o número já não consta em outra ficha técnica aberta (`EATEC`). Também valida, para produtos com
  controle de IMEI/hexa, que o `HEX_EST` do item bate com a NF de origem (`ENFV`). Mensagens
  literais: `"Houve divergencia entre os dados coletados na Conferencia e os dados constantes no
  Checklist ! A entrada nao sera efetivada !"`, `"O numero de serie ... ja consta na ficha tecnica
  ...! A entrada nao sera efetivada !"`, `"Hexa/Imei nao localizado ou nao informado na coleta !!"`,
  `"A nota fiscal vinculada ao hexa nao corresponde a nota fiscal informada !"`.

---

## Integração com Regime Especial (`libregime.prg`)

As únicas funções de `libregime.prg` que tocam nas tabelas do escopo (`frsdv`/`edevprod`) fazem
parte de um padrão consistente de **redirecionamento de filial operacional**, usado para o "Regime
Especial" de ICMS (provavelmente ligado à centralização fiscal em CD SP/filial `63`/`33`, já
documentado em outro levantamento sobre `libregime.prg` no módulo fiscal de transferência entre
CDs). O padrão, repetido para várias tabelas, é: **antes** do go-live do regime especial
(`lGoLiveReg()`), a função é um "passthrough" (devolve o argumento recebido sem alteração); **depois**
do go-live, ela desvia a operação física para uma filial diferente da filial fiscal, guardada num
campo específico da tabela, **somente quando a nota pertence à filial `cFilEstReg()` ou `cCdSp()`**
(as duas filiais fiscais centralizadoras do regime especial):

- **`cFilNfParc(cFil, ...)`/`GravaFilNfParc(cFil)`** (`libregime.prg:6290-6328`) — leem/gravam
  `FRSDV.DVFILENTR` (filial real de entrada da devolução parcial, quando a nota pertence à filial de
  regime especial). Usadas para resolver a "filial de devolução parcial" em vez da filial nominal da
  nota, em cenários de devolução do cliente.
- **`cFilEDevProd(cFil)`/`GravaFilDevProd(cFil)`** (`libregime.prg:6389-6419`) — leem/gravam
  `EDEVPROD.DFILENTR`, aplicando a mesma regra de redirecionamento à fila de pendência de entrada de
  devolução do cliente (`EDEVPROD`, já documentada na Fase 1). Chamada em `ganlib3.prg`
  (`GravaFilDevProd`, citado também na Fase 1 como origem da função `cFilEdevProd()`).
- Funções irmãs no mesmo padrão, mas sobre outras tabelas do fluxo de venda/devolução (não listadas
  no grep original deste levantamento, encontradas por proximidade de código):
  `lFilNfEntrIgual(cFil)`/`GravaFilNfEntr(cFil)` sobre `FRSAID.SFILENTR`, e `GravaFilNfSaid(cFil)`
  sobre `ERENT.TFILFAT`.

**Nenhuma função de `libregime.prg` referencia `FDEVFOR`/`PDEVFOR`/`PDEVCOMP`** — ou seja, até onde
este levantamento identificou, o fluxo de devolução a fornecedor não é afetado pelo mecanismo de
redirecionamento de filial do Regime Especial. **[VALIDAR]**: como a devolução a fornecedor também
pode ocorrer a partir de um CD centralizador, vale confirmar com a área fiscal se essa ausência é
intencional (a devolução a fornecedor sempre usa a filial real, nunca a filial de regime especial) ou
se é uma lacuna de cobertura fiscal não identificada pelo grep.

---

## `gan_23f.prg`, `gan_467.prg`, `gan_467_old.prg`: sem relação com devolução a fornecedor

Os três arquivos têm ocorrências reais de `ftrocas`/`frsdv`/`edevprod` (139, 51 e 51,
respectivamente — não são "arquivos-fantasma" como outros `gan_N.prg` já identificados em
levantamentos anteriores), mas **nenhuma ocorrência de `fdevfor`/`pdevcomp`/`pdevfor`** em nenhum
dos três. O conteúdo real encontrado é:

- **`gan_23f.prg`** — tela de faturamento/venda em loja (já citada na Fase 1 como
  "`gan_23f.prg` — módulo de faturamento/venda loja, consulta devoluções parciais no atendimento").
  Os hits de maior concentração são em `AplicarLayout` (49 ocorrências — utilitário genérico de
  mapeamento de campos, sem lógica de negócio específica de troca) e nas funções
  `monta_troca`/`gera_troca` (`gan_23f.prg:51066-51587`), que implementam uma checagem de fraude
  para **lista de casamento** (presentes de casamento): antes de permitir uma nova troca de um item
  da lista, consulta `FRSDV` (e, em fallback, `FRSAID.SNFENTR`) para verificar se aquele item
  específico da lista já foi devolvido/trocado anteriormente, evitando dupla-troca do mesmo
  presente. Sem relação com devolução a fornecedor.
- **`gan_467.prg`/`gan_467_old.prg`** — arquivo-par (versão atual e versão antiga, mesma contagem de
  51 hits cada, sugerindo que um é herdeiro direto do outro); não foram lidos em profundidade por não
  conterem `fdevfor`/`pdevcomp`/`pdevfor` e por já estar confirmado, pela Fase 1 e por este
  levantamento, que a lógica de devolução a fornecedor mora inteiramente em `gan_1.prg`/`gan_2.prg`/
  `ganlib1.prg`. **[INFERÊNCIA]**: dado o padrão observado em outros arquivos `gan_N.prg` do
  repositório (nomes que não refletem o conteúdo, por reuso de números de tela/menu ao longo de
  décadas), o conteúdo real desses dois arquivos provavelmente cobre outro módulo de negócio que
  também referencia `FTROCAS` tangencialmente (ex.: consulta de status de troca em alguma tela de
  atendimento) — não investigado a fundo por estar fora do escopo de devolução a fornecedor.

---

## Resumo para reimplementação em Java

1. **Modelo de estados**: `PDEVCOMP` (pedido pendente) → confirmação → `FRSAID` (NF real) +
   `FDEVFOR` (linha de relatório definitiva) é uma máquina de estados de duas etapas com
   cancelamento total (não há estado "parcialmente cancelado"). O Modo A (emissão direta,
   `lPed_dev_compra=.F.`) pula a etapa de pedido pendente e grava `FDEVFOR` na hora. Recomenda-se
   modelar isso como um agregado `PedidoDevolucaoFornecedor` com estado `PENDENTE`/`EMITIDO`/
   `CANCELADO`, e não replicar a distinção "duas tabelas quase idênticas" (`PDEVFOR`/`FDEVFOR`) do
   legado — usar uma única tabela com um campo de status resolve o mesmo problema de forma mais
   limpa.
2. **Efeitos colaterais devem ser transacionais**: a emissão/cancelamento mexe em pelo menos 6
   tabelas além do pedido em si (ficha técnica, rastreamento serializado, estoque/reserva,
   rastreabilidade fiscal, contabilização, NFe) — no Java, isso deveria ser um caso de uso único com
   todos os efeitos dentro da mesma transação de banco, ao contrário do legado que os executa como
   uma sequência de `rec_lock`/`replace`/`unlock` sem transação global visível.
3. **`QTD_FALTA`/`QTD_AVARIA` são um corte binário simplificado** (motivo 10 = falta; qualquer outro
   motivo = avaria) — se o sistema novo precisar de uma taxonomia de motivos mais rica no relatório,
   isso precisa ser redesenhado, não replicado.
4. **A contabilização SAP da devolução a fornecedor não tem tratamento fiscal dedicado** identificado
   neste levantamento — ela cai no fluxo genérico de "NF de Saída". Antes de reimplementar, validar
   com o time fiscal/contábil se isso é intencional (mesma regra contábil de qualquer NF de saída,
   diferenciada só pela Natureza da Operação/CFOP do documento) ou se há uma regra especial que este
   levantamento não alcançou (ela estaria dentro de `NF_OUTRAS`/`ganlib1.prg`, cujas ~13.000 linhas
   não foram lidas por completo).
5. **A ausência de integração WMS e de exportação de BI para `FDEVFOR`** deve ser tratada como uma
   decisão de escopo a confirmar, não como uma lacuna a copiar cegamente — se o negócio espera que o
   sistema novo notifique o armazém ou alimente relatórios gerenciais sobre devolução a fornecedor,
   isso precisa ser um requisito novo, não uma "regra herdada".
6. **Pontos explicitamente marcados `[VALIDAR]`** (recapitulados): significado exato de `DR`/`DG` e
   do encadeamento entre eles; consumidor atual do relatório `FDEVFOR`/T1; se a devolução física ao
   fornecedor é hoje comunicada ao WMS por algum caminho não encontrado; consistência do campo
   `TIPO_DEV` entre os dois modos; exclusão das filiais `67`/`62` da classificação CD em `lib_bi.prg`;
   se a gravação de `RAV_*`/`RD_RUA` do retorno de conferência WMS foi migrada para outro lugar do
   código após 2020 ou é uma lacuna real; e se a ausência de redirecionamento de filial de Regime
   Especial para `FDEVFOR`/`PDEVCOMP` é intencional.
