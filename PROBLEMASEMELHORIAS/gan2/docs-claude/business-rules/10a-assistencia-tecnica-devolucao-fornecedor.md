# Assistência Técnica (RMA — EATEC) e Devolução de Compra ao Fornecedor (PDEVCOMP)

> Reconstruído por engenharia reversa do código-fonte xHarbour/Harbour do GAN (ERP Fast Shop S.A.),
> banco Oracle via SQLRDD. Complementa o levantamento de dados em
> [`data-model/11-integracoes-externas-rh-diversos.md`](../data-model/11-integracoes-externas-rh-diversos.md)
> (seções `EATEC` linhas 10-100, `EATEC_LOG` linhas 103-136, `EATEC_R` linhas 139-176, `EFICHATR`
> linhas 832-869, `PDEVCOMP` linhas 426-484, `PDEVCOMPITENS` linhas 487-544), lido integralmente antes
> desta análise. Este documento cobre **comportamento real**: a máquina de estados completa da ficha
> técnica, os cinco caminhos distintos de arquivamento `EATEC → EATEC_R` encontrados no código, a
> triagem/retriagem, o vínculo com a ficha WMS `EFICHATR`, e o fluxo de devolução de compra ao
> fornecedor (`PDEVCOMP`/`PDEVCOMPITENS`/`PDEVFICHAT`).
>
> Toda regra cita `arquivo.prg:linha`. Trechos sem confirmação direta no código estão marcados
> **[INFERÊNCIA]**. Mensagens de erro/alerta são citadas literalmente entre aspas.

## Metodologia e escopo efetivo

Lidos por inteiro: `manut_eatec.prg` (2.110 linhas — CRUD principal), `del_ficha.prg` (140 linhas),
`alt_ficha.prg` (105 linhas), `dupl_ficha.prg` (183 linhas), `etiqfichaenc.prg` (149 linhas).

Lidos parcialmente via leitura dirigida (cabeçalho + primeiras ~300 linhas de contexto de negócio):
`import_ficha.prg` (1.237 linhas — layout de CSV e regras de inferência de status), `res_tecn.prg`
(991 linhas — na verdade **não é** "resultado técnico"; é o job batch de liberação de reserva técnica
de estoque, ver seção 7). `inv_ficha.prg` e `inv_nserie.prg` (inventário por ficha/série) **não foram
lidos em profundidade** — apenas listadas as funções via grep (ver seção de validação humana).

Arquivos gigantes (`ganlib2.prg` 86.485 linhas, `ganlib3.prg` 74.426 linhas, `gan_1.prg`, `gan_2.prg`,
`emiss_nfcompl.prg` 4.154 linhas de uma única função `emiss_nfcompl()`): metodologia foi grep de
`eatec->|eatec_log->|eatec_r->|efichatr->|pdevcomp->|GeraLogAt(` seguido de leitura dirigida do corpo
das funções relevantes. Funções lidas por inteiro ou quase por inteiro dentro desses arquivos:

- `GeraLogAT()`, `StatusAT()`, `EventoAT()`, `volta_status_eatec()` — `ganlib2.prg:76782-77047` e
  `81608-81654` — o motor central de log/estado.
- `TriagemAT()` — `ganlib2.prg:76084-76489` — triagem e retriagem.
- `OrcamentoAT()` / `fn_OrcAT()` — `ganlib2.prg:76492-76750` — orçamento de conserto.
- `ass_tec()` — `ganlib2.prg:62609-63619` (parcial, ~700 linhas lidas de ~1000) — criação de ficha a
  partir do fluxo de trocas (`ftrocas`).
- `grava_dados_td/sc/qr/eq()` — `ganlib3.prg:39876-40063` — atualização de campos de NF por tipo de
  documento (TD/SC/QR/EQ).
- Trechos de `gan_1.prg` (30140-30223, 33500-33600, 38300-38650) e `gan_2.prg` (14958-15560,
  `Detalhes_Pedido_devolucao_compras`) — fechamento/arquivamento de ficha ao emitir NF de
  devolução/troca-garantia/outras-saídas, e o fluxo completo do "Pedido de Devolução de Compra" (PDC).
- Trecho de `canc_dev.prg` (linhas 1-100, 300-530) — os ramos que tocam `EATEC`/`EATEC_LOG` dentro da
  rotina genérica de cancelamento de documentos (a rotina cobre dezenas de tipos de NF, não só EATEC).
- `emiss_nfcompl.prg` (linhas 3200-3400) — criação do cabeçalho `PDEVCOMP`.

`res_tecn.prg`, apesar do nome dado pela Fase 1 ("resultado técnico — vínculo com assistência
técnica"), **não tem nenhuma referência a `EATEC`** (confirmado por grep, zero ocorrências). É na
verdade o job de liberação de reservas técnicas de estoque (`ESTOQRES`) expirado, com uma proteção
específica para reservas de PDC — documentado na seção 7 por sua relevância ao fluxo de devolução ao
fornecedor.

---

## 1. A máquina de estados da ficha técnica (`AST_FICHA`)

O valor de `EATEC->AST_FICHA` (e o equivalente em `EATEC_LOG->AST_FICHA`, gravado a cada evento) é uma
lista fechada de 11 valores, confirmada por **duas** funções gêmeas e independentes no código —
`ast_ficha()` em `manut_eatec.prg:1521-1533` (usada na tela de ajuste manual de status) e `StatusAT()`
em `ganlib2.prg:76958-76985` (usada nas consultas gerais) — que retornam exatamente os mesmos rótulos:

| Valor | Rótulo (literal do código) | Fonte |
|---|---|---|
| 0 | *(vazio)* | `manut_eatec.prg:1522` |
| 1 | Aguardando Coleta | `manut_eatec.prg:1523`, `ganlib2.prg:76964` |
| 2 | Transferido para AT | `manut_eatec.prg:1524`, `ganlib2.prg:76966` |
| 3 | Aguardando Triagem | `manut_eatec.prg:1525`, `ganlib2.prg:76968` |
| 4 | Triagem Concluída | `manut_eatec.prg:1526`, `ganlib2.prg:76970` |
| 5 | Em terceiros | `manut_eatec.prg:1527`, `ganlib2.prg:76972` |
| 6 | Em aprovação de orçamento | `manut_eatec.prg:1528`, `ganlib2.prg:76974` |
| 7 | Aguardando retorno TROCA/GARANTIA | `manut_eatec.prg:1529`, `ganlib2.prg:76976` |
| 8 | Cancelada | `manut_eatec.prg:1530`, `ganlib2.prg:76978` |
| 9 | Encerrada | `manut_eatec.prg:1531`, `ganlib2.prg:76980` |
| 10 | Finalizado Manualmente | `manut_eatec.prg:1532`, `ganlib2.prg:76982` |

O comentário no próprio código confirma que este é o dicionário oficial: `*- Status da ficha` / `*- De
ganlib2.prg, funcao GeraLogAt()` (`manut_eatec.prg:1519-1520`) — ou seja, o desenvolvedor original já
sabia que a lista vive fisicamente em `ganlib2.prg` e a duplicou aqui só para exibição em tela.

### 1.1 O catálogo de eventos (`AEV_FICHA`) — `EventoAT()`, `ganlib2.prg:76990-77047`

Cada linha de `EATEC_LOG` também grava um código de evento (`AEV_FICHA`, 1 a 25), que é o "porquê" da
mudança de status. Lista completa (a Fase 1 só havia confirmado o valor 17 via `canc_dev.prg`):

| Evento | Descrição literal | Status normalmente associado |
|---|---|---|
| 1 | Ficha tecnica criada | 1 ou 3 |
| 2 | Ficha tecnica cancelada | 8 ou 10 |
| 3 | Transferido para AT | 2 |
| 4 | Canc.da Transferencia para AT | — |
| 5 | Confirmacao de entrada | 3 ou 4 |
| 6 | Canc.de Entrada | 2 |
| 7 | Triagem realizada | 4 |
| 8 | Tratativa de triagem | 6 ou 9 |
| 9 | Envio/conserto (SC) | 5 |
| 10 | Canc.do Envio/Conserto (SC) | — |
| 11 | Orcamento lancado no sistema | 6 |
| 12 | Orcamento aprovado | 4 |
| 13 | Enviado para Loja (TQ) | — |
| 14 | Canc.do Envio Loja (TQ) | — |
| 15 | Devolucao de Compra (DC) | 9 |
| 16 | Canc.Devolucao de Compra (DC) | — (**nunca disparado**, ver §6.4) |
| 17 | Retorno de Assistencia (QR) | 4 |
| 18 | Canc.Retorno de Assistencia (QR) | 5 |
| 19 | Retorno assistencia s/solucao | — |
| 20 | Troca/Garantia emitida (TA) | 9 |
| 21 | Produto transferido para rua B | — |
| 22 | Baixado por Inventario | — |
| 23 | Emissao NF Outras Saidas (OS) | 9 |
| 24 | Ajuste manual de ficha tecnica – Reversa | (o status usado no ajuste) |
| 25 | Re-triagem realizada | 4 |

*Fonte: `ganlib2.prg:76994-77045`.*

### 1.2 O motor único de transição: `GeraLogAT()` (`ganlib2.prg:76782-76953`)

**Toda** mudança de estado passa (ou deveria passar — ver §8 sobre exceções) por esta função, chamada
com `(nNumFicha, nEvento, nStatus, cObs [, nEmp, cFil, cTipoDoc, nNumDoc, cSerie])`. Ela:

1. Determina a próxima sequência de log (`MAX(ASEQ_LOG)+1` por ficha).
2. Fecha a ocorrência de log anterior (`ADT_FIM`/`AHR_FIM`/`AUSER_FIM` = agora).
3. Insere a nova linha em `EATEC_LOG` com o evento, o novo status e a observação.
4. **Se `nStatus == 9` (Encerrada)**, já grava `ADT_FIM`/`AHR_FIM`/`AUSER_FIM` na própria linha nova
   (a ocorrência nasce e morre no mesmo instante) — `ganlib2.prg:76828-76832`.
5. Localiza a ficha primeiro em `EATEC`; se não encontrar, tenta em `EATEC_R` (`ganlib2.prg:76837-76842`)
   — e atualiza `AST_FICHA` na tabela em que a encontrou.
6. `oSQL2:commit()`.

Existe uma versão paralela em DBF (não-Oracle) idêntica em efeito (`ganlib2.prg:76848-76952`), mantida
por compatibilidade — o sistema está em transição para Oracle (comentários `RFS36907 - Migracao
Oracle` espalhados por todo o domínio).

---

## 2. Criação da ficha técnica — três pontos de entrada distintos

### 2.1 Manual — "Gerar a partir da NF de Venda" (`NfVenda()`, `manut_eatec.prg:141-307`)

Fluxo operado por um atendente: informa filial + NF de origem, o sistema localiza o *checklist* de
troca (`FTROCAS`) associado, valida existência em `FTROCAS_CP` (itens do checklist) e `FC_OCORR`
(ocorrência da troca), pede código de produto + série, e bloqueia duplicidade:

> `"Ficha tecnica ja existente.... "` (busca em `EATEC`, `manut_eatec.prg:218`)
> `"Ficha tecnica ja existente em RESOLVIDOS .... "` (busca em `EATEC_R`, `manut_eatec.prg:223`)

O `AFLAG` da ficha nasce derivado do tipo de devolução do checklist: `"G"` se `CDVTIP == "TB"`, `"F"`
se a ocorrência é `"A1"`, senão `"E"` (`manut_eatec.prg:284`). O `AMOTIVO` é `"B"` (Defeito
Funcional) se ocorrência `"A1"`, `"A"` (Avaria) se `RET_AVARIA=="S"` ou ocorrência `"A6"`, senão `"C"`
(Reincidência) (`manut_eatec.prg:287`). Gera evento 1 (Ficha criada) imediatamente após o insert
(`manut_eatec.prg:298-301`).

### 2.2 Manual — "Gerar a partir do código do produto + série" (`ProdutoSerie()`, `manut_eatec.prg:310-468`)

Fluxo alternativo sem NF de origem, usado tipicamente para produto já com defeito conhecido. Pergunta
explicitamente **"Esta ficha se encontra em poder de terceiros??"** (`manut_eatec.prg:375`) — se sim,
pede os dados da nota de envio (SC) e **já nasce com `AST_FICHA = 5` (Em terceiros)**, pulando os
estados intermediários (`manut_eatec.prg:449-462`). Validação de número de série igual ao dono da nota
SC: **"ERRO NA DATA ^ A data informada nao esta condizente com a da nota"** e **"ERRO TRANSACIONADOR
^O transacionador informado nao e o mesmo da nota"** (`manut_eatec.prg:391,395`).

### 2.3 Automática — `ass_tec()` (`ganlib2.prg:62609-...`), disparada pelo fluxo de trocas/devolução de venda

É a função central chamada pelo restante do sistema (emissão de NF de devolução/troca, `gan_1.prg`)
sempre que uma mercadoria com defeito precisa de acompanhamento técnico. Recebe produto, permite (ou
não, via parâmetro `pvl`) digitar/gerar o número de série, e valida uma bateria de regras antes de
liberar a criação:

- Número de série duplicado na própria `EATEC`: **"Indevido, ja' possuo este No. de Serie, nao posso
  aceitar..."** (`ganlib2.prg:62687`).
- Série "fake" (regra anti-fraude/anti-digitação): **"O numero de serie informado nao e' valido ! ^
  Nao podera' existir numeros do tipo: 12345, 111111, AAAAA."** — bloqueio total (título do alerta
  `"B L O Q U E I O"`, `ganlib2.prg:62680-62682`), delegado à função `valida_char()`.
- Se documento é `TD`/`WD` e a filial do produto é diferente da filial emitente (exceto regra
  específica de filial `18`/RJ): **"Indevido, este numero de serie nao pertence a esta unidade..."**
  (`ganlib2.prg:62700`).
- Se `SC` e produto já enviado para assistência (`ANF_ENV` preenchido): **"Indevido, produto ja
  enviado para assistencia tecnica. Cancelar NF."** (`ganlib2.prg:62712`) — bloqueia reenvio duplicado.
- Se `TQ` (troca em loja) e produto ainda não retornou da assistência (`ANF_RET==0 .and. ANF_ENV>0`):
  **"Indevido, produto nao retornado da assistencia tecnica. Cancelar NF."** (`ganlib2.prg:62716`).
- Se `TQ` e a filial de origem do checklist não bate com a filial do produto (nem é a matriz `"01"`):
  **"Indevido, produto nao pertence a filial de remessa. Cancelar NF."** (`ganlib2.prg:62720`).

Quando `pv >= "CP"` (categoria "CP" — produto de terceiros/marketplace [INFERÊNCIA]), o custo líquido
de troca (`ACUSTRLQ`) é calculado a partir da **última compra** localizada em `EMOVIMTO`/`ERECOMP`:
`custo = preço + (preço×IPI%) − (preço×ICMS%)` (`ganlib2.prg:62806`); se nenhuma compra anterior for
encontrada, a rotina **aborta com falha silenciosa** (`return` sem `MyAlert` de bloqueio visível além
de `"Nao foi encontrado movimentacao deste item para valorizacao."`, `ganlib2.prg:62808-62810`).

Quando a criação vem de um checklist de troca (`pCheckList = .t.`), `ADOASAC`/`APROTDOA` (indicador e
protocolo de doação) são copiados diretamente de `FTROCAS->RDOASAC`/`RPRODOA`
(`ganlib2.prg:62882`) — ou seja, **a decisão de doação nasce no módulo Trocas (`trocas.prg:4221`,
fora do escopo deste documento) e é apenas herdada pela ficha técnica**, não decidida aqui.

---

## 3. Triagem e re-triagem (`TriagemAT()`, `ganlib2.prg:76084-76489`)

### 3.1 Diferença entre 1ª triagem e retriagem

O código usa **dois pares de campos** por ficha: `ADT_TRI/AOBS1_TRI/.../ACLASS_TRI` (triagem "ativa")
e `ADT_TRI2/AOBS1_TRI2/.../ACLASS_TR2` (triagem "arquivada"), controlados pelos flags booleanos
`ATRIAGEM` (já foi triado ao menos uma vez) e `ATRIAGEM2` (já foi re-triado ao menos uma vez).

**Achado de nomenclatura enganosa [confirmado no código, não inferência]:** quando a *primeira*
retriagem acontece, os dados da triagem original são **movidos** dos campos sem sufixo para os campos
`_2`, e os dados da nova retriagem passam a ocupar os campos sem sufixo (`ganlib2.prg:76161-76182`).
Ou seja, `ACLASS_TRI` não significa "classificação da 1ª triagem" nem `ACLASS_TR2` "classificação da
2ª triagem": os campos sem sufixo sempre contêm **a classificação mais recente**, e os campos `_2`
sempre contêm **a classificação anterior a essa**. `ATRIAGEM2` também não significa "existe uma 2ª
triagem" no sentido literal, e sim "já ocorreu pelo menos uma retriagem" — a partir da qual os campos
`_2` ficam congelados (a lógica só grava neles uma vez, `ganlib2.prg:76428-76437`, e nunca mais depois
disso, então uma 3ª, 4ª... retriagem sobrescreve apenas os campos sem sufixo, perdendo o histórico
intermediário).

### 3.2 Quem pode re-triar

Ficha já triada (`ATRIAGEM = .T.`) só permite nova edição se o usuário estiver na régua
`_PERMALTRIAGEM` ou for `master`, **e** a ficha não estiver encerrada nem "em terceiros"
(`ganlib2.prg:76152`); caso contrário a tela abre em modo **somente-visualização**
(`lSoVisualiza`). Ficha "em terceiros" bloqueia qualquer triagem: **"Produto encontra-se em
terceiros. Triagem nao pode ser realizada"** (`ganlib2.prg:76231`).

### 3.3 Regra "Dentro/Fora" e doação (`DENTROREGR`, `MOTIVNDOA`)

Ao classificar a triagem (`ACLASS_TRI <> 0`), o operador é obrigado a responder **"Troca dentro da
regra FastShop?"** (`ganlib2.prg:76325`). Se **"Sim"**, grava `DENTROREGR = "S"` e exige escolher um
motivo da lista de `EATEC_DF` tipo `"D"` (Dentro). Se **"Não"**, grava `DENTROREGR = "N"` e exige um
motivo tipo `"F"` (Fora) — ambos obrigatórios via loop que não sai sem seleção: **"Necessario escolher
um motivo"** (`ganlib2.prg:76343,76368`). O texto do menu de ajuste manual (`manut_eatec.prg:1444-1462`)
lista os motivos "de fábrica" mais usados, por exemplo *"DENTRO - Sem acordo com fabricante"*, *"FORA
- Com defeito e sem embalagem"*, *"FORA - Bloqueio com senha e/ou aplicativo"*, *"FORA - Fora do
prazo"* — mas o campo aceita texto livre via opção "Especificar manualmente"
(`manut_eatec.prg:1462,1472-1477`).

Quando a ficha nasceu com `ADOASAC == "S"` (doação SAC pré-aprovada, herdada de `FTROCAS`, ver §2.3),
a classificação de triagem é restrita a `1` (única classe aceita): `... .and.
if(cDoaSacSN="S",nClass_tri==1,.t.)` (`ganlib2.prg:76310`, comentado como bloqueio pedido "a Pedido do
Vitor" em `ganlib2.prg:76255`) — **a menos que o usuário tenha permissão de `_PERMALTRIAGEM`**, caso em
que essa trava é ignorada (`ganlib2.prg:76298-76304` usa o `valid` sem a cláusula extra).

### 3.4 Log da triagem

Grava evento **7** (Triagem realizada) na primeira vez, ou **25** (Re-triagem realizada) se
`lRetriagem` e a classificação mudou (`ganlib2.prg:76458-76470`); se a classificação **não** mudou,
grava evento 7 mesmo em retriagem, com texto `"TRIAGEM MODIFICADA DE X PARA Y"`
(`ganlib2.prg:76465`) — **inconsistência**: o evento 25 só é usado quando há mudança real de
classe, então uma "retriagem" que apenas atualiza observações continua sendo logada como evento 7,
indistinguível de uma 1ª triagem no relatório de eventos.

---

## 4. Orçamento de conserto (`OrcamentoAT()`/`fn_OrcAT()`, `ganlib2.prg:76492-76750`)

Fluxo simples de CRUD em `EATEC_ORC` (fora do escopo de campos deste documento, mas central ao
processo): lançamento de orçamento (fornecedor, valor mão-de-obra, valor peças, descrição) gera evento
**11** com status **6** (Em aprovação de orçamento) (`ganlib2.prg:76640-76643`). A aprovação é uma
ação de um clique de **qualquer usuário logado** — não há segunda assinatura, alçada por valor, nem
verificação de que o aprovador seja diferente de quem lançou o orçamento:

```
if nOpOrc=2 .and. lAprovar
   ...
   if sn("Confirma aprovacao do orcamento [SN]")
      ... replace aaprovado with .t., alogin_apr with sen_nome, ...
```
*(`ganlib2.prg:76699-76715`)* — gera evento **12** (Orçamento aprovado) com status **4** (retorna a
Triagem Concluída/tratativa). **Não há gate humano de segregação de função aqui** (ver §8).
Orçamento já aprovado não pode ser excluído: **"Nao e possivel excluir orcamento aprovado ..."**
(`ganlib2.prg:76742`).

---

## 5. Envio e retorno da assistência técnica — as quatro funções `grava_dados_*`

Localizadas em `ganlib3.prg:39876-40063` (idênticas em `ganlib3_new.prg`/`ganlib3_old.prg`, que
parecem cópias de versões anteriores do mesmo arquivo — ver §8). Cada uma é chamada pelo emissor de NF
correspondente e atualiza campos específicos da ficha + grava o log:

| Função | Tipo de NF | Campos atualizados | Evento | Novo status |
|---|---|---|---|---|
| `grava_dados_td()` | TD (transferência p/ AT) | `ANF_TR`, `ADT_TR`, limpa `AREM_FL`/`AREMITO`/`ADT_REM` | 3 | 2 (Transferido p/ AT) |
| `grava_dados_sc()` | SC (envio p/ conserto) | `AFOR`, `ANF_ENV`, `ADT_ENV`, `ATELFOR` (telefone do fornecedor via `SCADGER`) | 9 | 5 (Em terceiros) |
| `grava_dados_qr()` | QR (retorno da assistência) | `ANF_RET`, `ADT_RET` | 17 | 4 (Triagem concluída/tratativa) |
| `grava_dados_eq()` | EQ (entrada por remito) | `AREMITO`, `ADT_REM`, `AREM_FL` | 5 | 3 se `!ATRIAGEM`, senão 4 |

*Fonte: `ganlib3.prg:39911-40059`.*

Ponto notável em `grava_dados_td()`: se a filial de emissão está na lista de filiais de "Operador
Logístico" (`FiliaisOpLog()`) e o tipo de documento está liberado na régua `_EMISSAO_NF_FILOPLOG`, a
`AFIL` da ficha é **reescrita** para a filial obtida via `GetFilialsParamto()` em vez da filial real do
documento (`ganlib3.prg:39901-39903`) — regra específica de operador logístico terceirizado, comentário
`DMND0001872`.

`grava_dados_sc()` tem um parâmetro `pLimparNFRet` que, quando `.T.`, **zera** `ANF_RET`/`ADT_RET`
(`ganlib3.prg:39957-39960`) — reenvio de um produto que já havia retornado sem solução, limpando o
retorno anterior antes de gravar o novo envio.

---

## 6. Cancelamento de documentos vinculados à ficha (`canc_dev.prg`)

`canc_dev.prg` **não é uma rotina de EATEC** — é o cancelador genérico de dezenas de tipos de
documento do GAN (2.771 linhas, `Main()` único). Apenas alguns ramos, identificados pelo tipo de
documento (`c3`), tocam `EATEC`/`EATEC_LOG`:

### 6.1 Cancelamento de remito de entrada (`EQ`/`WF`/`AW`/`BW`)

Localiza fichas por `AFIL+AREMITO+ANF_TR`, zera `AREMITO`/`ADT_REM`/`AREM_FL`, grava evento **6**
(Cancelamento de entrada) com status **2** (Transferido p/ AT) — ou seja, desfaz exatamente o efeito
de `grava_dados_eq()` (`canc_dev.prg:364-429`).

### 6.2 Cancelamento de retorno de assistência (`QR`/`I2`)

Este é o trecho que a Fase 1 identificou parcialmente como "validação do evento 17". O código **não
valida** um evento 17 pré-existente como pré-condição de bloqueio — ele **usa** o evento 17 como
critério de busca: consulta `EATEC_LOG` filtrando `AEV_FICHA = 17` (Retorno de Assistência) casado pela
chave do documento (empresa+filial+número+série) para encontrar **quais fichas** foram afetadas pelo
QR que está sendo cancelado (`canc_dev.prg:439-446`, versão Oracle; `canc_dev.prg:494` versão DBF:
`if eatec_log->aev_ficha=17 .and. ...`). Para cada ficha encontrada, zera `ANF_RET`/`ADT_RET` e grava
evento **18** (Cancelamento de Retorno de Assistência) com status **5** (volta para Em terceiros)
(`canc_dev.prg:462-470`) — desfaz exatamente o efeito de `grava_dados_qr()`.

### 6.3 Reversão apenas nos dois cenários acima

Dos 25 eventos do catálogo, **apenas os eventos 3/6 (TD/cancelamento) e 9/18 (SC/cancelamento QR)** têm
caminho de reversão implementado em `canc_dev.prg`. Não há reversão simétrica para:
- Cancelamento de envio SC (evento 10, "Canc.do Envio/Conserto (SC)") — catalogado em `EventoAT()` mas
  sem nenhum `GeraLogAt(...,10,...)` encontrado em todo o código-fonte pesquisado.
- Cancelamento de transferência para loja (evento 14).

### 6.4 Cancelamento de Devolução de Compra (evento 16) — **evento morto**

O catálogo define evento 16 ("Canc.Devolucao de Compra (DC)"), mas **nenhuma chamada
`GeraLogAt(..., 16, ...)` existe em todo o código-fonte pesquisado** (grep exaustivo, zero
ocorrências). Isso significa que, quando uma NF de Devolução de Compra (tipo `DC`, que fecha e arquiva
a ficha — ver §7.3) é posteriormente **cancelada** pelo módulo fiscal genérico, **a ficha técnica
correspondente não é automaticamente reaberta/desarquivada** — ela permanece em `EATEC_R` com status 9
(Encerrada) e evento 15 no log, sem qualquer rastro do cancelamento da NF que a fechou. A única forma
de destravar isso é a recuperação manual (`RecuperarFicha()`, §7.4). **[Achado — anti-padrão,
recomendado para validação humana, ver §9.]**

---

## 7. Arquivamento `EATEC → EATEC_R`: cinco caminhos distintos (não um único job batch)

A Fase 1 não localizou "a" rotina de arquivamento e levantou a hipótese de um job/SQL externo. A
leitura completa do domínio mostra que **não existe um único job de arquivamento** — existem **cinco
pontos de código independentes**, todos disparados por ações de usuário ou por regras de negócio
específicas, nunca por um agendador:

### 7.1 Manual — "Mover fichas técnicas para RESOLVIDOS" (`MovResolvidos()`, `manut_eatec.prg:616-697`)

Opção 4 do menu principal. Após confirmação (`"Confirma movimentacao da ficha tecnica para RESOLVIDO
??"`), copia o registro de `EATEC` para `EATEC_R` e grava `ADTDEST`/`AHR_DEST` = agora. Evento **2**
(Ficha cancelada) com status **10** (Finalizado Manualmente) (`manut_eatec.prg:688-691`).
**Inconsistência confirmada no código:** o ramo Oracle grava `EATEC_R->ASTATUS := "1"`
(`manut_eatec.prg:671`) enquanto o ramo DBF grava `ASTATUS := "10"` (`manut_eatec.prg:680`) para a
**mesma ação lógica** — `ASTATUS` (campo de texto livre, distinto de `AST_FICHA`) fica com valores
diferentes dependendo de qual backend está ativo.

### 7.2 Automático — saída da "rua D" via transferência WMS (`gan_1.prg:38570-38602`, função `Efetiva_Ficha_TR`)

Quando um item cuja ficha técnica está pendente é fisicamente transferido para fora da rua D (posição
de triagem) pelo WMS via `EFICHATR`, a ficha é arquivada como efeito colateral do movimento de estoque,
com `EATEC_R->ASTATUS := "6"`. **Achado de bug/inconsistência:** o ramo Oracle
(`gan_1.prg:38571-38583`) faz a cópia + seta `ASTATUS` mas **não chama `GeraLogAt()`** — não há
nenhuma linha nova em `EATEC_LOG` registrando o fechamento; o ramo DBF legado
(`gan_1.prg:38586-38602`) **sim** chama `GeraLogAt(eatec_r->anum_ficha, 8, 9, "Produto transferido
para a RUA " + efichatr->rua_dest, ...)`. Ou seja, no caminho hoje em produção (Oracle), fichas
arquivadas por este gatilho **não deixam rastro de evento no log** — apenas o `ASTATUS="6"` denuncia a
origem.

### 7.3 Automático — emissão de NF de Devolução de Compra / Troca em Garantia / Outras Saídas (`gan_1.prg:30145-30223`, `gan_2.prg:15410-15525`)

Ao emitir NF de tipo `DC`/`6D`/`DG`/`TA`/`D9`/`OS`/`D0`/`G0` vinculada a uma ficha (produto+série
digitados no corpo da nota), dois sub-caminhos:

- **Fora de um Pedido de Devolução de Compra** (`!lped_dev_compra`): a ficha é arquivada
  imediatamente, `ASTATUS := "6"`, evento **15** (DC) ou **20** (`c1="TA"`, Troca/Garantia) ou **23**
  (`c1="OS"`, Outras Saídas) com status **9** (Encerrada) (`gan_1.prg:30192-30218`).
- **Dentro de um Pedido de Devolução de Compra** (`lped_dev_compra`): a ficha **não** é arquivada
  aqui — apenas vinculada ao pedido via tabela de junção `PDEVFICHAT` (`PEDIDO` + `FICHATEC`)
  (`gan_1.prg:30206-30217`). O arquivamento efetivo só ocorre quando o pedido é **convertido** em NF
  de fato, em `Detalhes_Pedido_devolucao_compras()` (`gan_2.prg:14958`), que itera `PDEVFICHAT`
  (`gan_2.prg:15475-15523`) e para cada ficha vinculada arquiva com o mesmo padrão (`ASTATUS="6"`,
  evento 15/20/23, status 9) — ver §7.5 sobre o mecanismo legado paralelo `SFICHATEC`.

### 7.4 Recuperação manual `EATEC_R → EATEC` (`RecuperarFicha()`, `manut_eatec.prg:700-789`)

Caminho inverso: copia de volta para `EATEC`, limpa `ADTDEST`/`AHR_DEST`, e **reverte o status para o
estado anterior ao último evento de log**, via `volta_status_eatec()` (`ganlib2.prg:81612-81653`): a
função varre todo o histórico de `EATEC_LOG` da ficha e usa o **penúltimo** par (status, evento) —
`nStatusANT`/`nEventoANT` — regravando-o como um novo evento com mensagem padrão `"FICHA RECUPERADA
POR <usuário> EM <data> <hora>"` (ou mensagem customizada). Não há nenhuma trava de quem pode
recuperar (nenhuma régua de permissão específica é checada nesta função) além do acesso ao menu
principal (`myat(sen_nome,_desenv)`, `manut_eatec.prg:108`). Há um trecho de validação por filial
**comentado no código-fonte** (`*cFilAtu:= if(...) ... *if at( cFilAtu , "30_53_54" ) = 0 ... myalert("Recuperacao
permitida somente para fichas das filiais 30 53 e 54")`, `manut_eatec.prg:746-750`) — restrição que
existiu e foi desativada, sem indicação de por quê.

### 7.5 Mecanismo `SFICHATEC` — legado desativado há mais de uma década

`PDEVCOMP->SFICHATEC` (campo único, N:1) é o mecanismo **original** de vínculo ficha-técnica ↔ pedido
de devolução, hoje **substituído** por `PDEVFICHAT` (tabela de junção N:N, permite um pedido fechar
várias fichas). Confirmação: **nenhuma linha do código-fonte pesquisado escreve em `SFICHATEC`** — grep
exaustivo por `SFICHATEC\s*(:=|with)` em todo o repositório não retorna nenhum resultado. O único uso
do campo é leitura, em dois blocos legados (`gan_2.prg:15431` e uma cópia análoga logo abaixo) que
começam com o comentário do próprio autor original:

```
// remover este bloco apos 01/04/2012
```
*(`gan_2.prg:15432`, repetido em contexto equivalente mais abaixo)* — comentário datado de **2012**,
ainda presente no código em 2026 (14 anos depois). Como o campo nunca é escrito, este bloco é
efetivamente **código morto** — a condição `If ! Empty(pdevcomp->SFICHATEC)` nunca é verdadeira em
dados gerados pelo sistema atual, mas pode ainda ser relevante para dados históricos antigos
(pré-2012) que não foram migrados/reprocessados. **[Achado — candidato a remoção, ver §9.]**

---

## 8. `EFICHATR` — ficha de triagem física WMS

A ficha de triagem (`gan_1.prg:37700-38700`, `ganlib2.prg`/`ganlib3.prg`/`lib_wms.prg` como bibliotecas
de apoio) controla a movimentação física do item dentro do armazém, com estados próprios no campo
`STATUS` (valores `"1"`, `"2"`, `"3"` confirmados no código: `"1"` = pendente de conferência coletor,
`"2"` = conferido/com série capturada, `"3"` = efetivado/transferido — `gan_1.prg:37840,37848,38055,
38350,38511`). O vínculo com `EATEC` (`FICHA_TEC`) é gravado em dois momentos:

- Na conferência do coletor, **somente se a rua de origem é `"D"`** (rua de triagem): busca a ficha
  técnica por produto+série e, se não achar, bloqueia com **"nao encontrei a ficha para este produto +
  numero de serie"** (`gan_1.prg:38343,38382`) — ou seja, **um item não pode sair fisicamente da rua D
  sem já ter uma ficha técnica aberta**.
- Na efetivação da transferência para a rua D (`gan_1.prg:38434-38512`): monta um array de valores
  (`AST_FICHA := 3`, `ADEF1..4` = observações da EFICHATR, `AFLAG := "G"`, `AMOTIVO` = motivo da
  EFICHATR) que é aplicado à ficha técnica via `pega_transf()`, e a `NF de devolução` (`ANF_DEV`) é
  recuperada de `FRSAID`/`FRSDV` pelo checklist vinculado (`POSSUICHK == "S"` +
  `CHECKLIST` → busca em `FTROCAS` por `Str(NFIR,1)+Str(CHECKLIST,9)`, `gan_1.prg:38445`).

O checklist (`POSSUICHK`/`CHECKLIST`) portanto não é validado por um "conteúdo" de itens dentro de
`EFICHATR` — ele é apenas a **chave de busca** para localizar o registro de `FTROCAS` (módulo Trocas,
fora do escopo deste documento) do qual são copiados defeito/observações/motivo para a ficha técnica.

---

## 9. Devolução de Compra ao Fornecedor — fluxo `PDEVCOMP`/`PDEVCOMPITENS`

### 9.1 Criação do cabeçalho (`emiss_nfcompl.prg:3284-3384`, dentro da função única `emiss_nfcompl()`)

`emiss_nfcompl()` é uma função genérica de emissão de NF de saída de ~4.150 linhas que cobre dezenas
de tipos de documento; o ramo `lPed_dev_compra` (`emiss_nfcompl.prg:3284`) monta o cabeçalho
`PDEVCOMP` com os valores fiscais já calculados no restante da função (ICMS/ICMS-ST/IPI/PIS/COFINS,
frete, encargo de compra) e grava `SCHAVEDOC` como referência cruzada ao documento de origem
(`cChaveDoctoEst`, `emiss_nfcompl.prg:3333,3369-3382`). Os itens (`PDEVCOMPITENS`) são gravados
posteriormente na mesma função (`emiss_nfcompl.prg:1998-2038`), copiando custo de reposição
(`RCUST`/`RCUSTF`/`RCUST_AVP` — custo simples, jurídico e AVP — average price ponderado), rateio de
frete e bônus por item, e a tributação (`RCODTRIB`) calculada por `retCodSituacaoTributaria()`.

### 9.2 Reserva técnica de estoque durante o pedido pendente

Enquanto o PDC está pendente de confirmação/emissão da NF final, o item fica com reserva de estoque
identificada por sessão `"PDC_" + chave do pedido` em `ESTOQRES` (`gan_2.prg:15381-15400`,
`res_tecn.prg:433-444,549-560`). O job batch de liberação de reservas expiradas (`res_tecn.prg`, ver
cabeçalho deste documento) tem uma exceção **explícita e comentada no próprio código** para nunca
derrubar essas reservas automaticamente:

```
/* Salafia inicio PDC_COM_RESERVA_TECNICA */
//Nunca derrubar a reserva tecnica de um PDC
If left( hRetEst:rsessao, 4 ) == "PDC_"
   ...
   // Pedido existe, nao remover.
   lTirarReserva := ! PDEVCOMP->( dbSeek( strtran( alltrim( hRetEst:rsessao ), "PDC_", "" ) ) )
Endif
```
*(`res_tecn.prg:433-444`, réplica idêntica em `res_tecn.prg:549-560` para o ramo DBF)* — a reserva só é
liberada se o `PDEVCOMP` correspondente **não existir mais** (pedido cancelado/apagado), nunca por
expiração de tempo como as demais reservas do sistema.

### 9.3 Fechamento: conversão do PDC em NF e arquivamento da(s) ficha(s)

`Detalhes_Pedido_devolucao_compras()` (`gan_2.prg:14958`) é a rotina que materializa o pedido em uma
`FRSAID` de saída real: copia o cabeçalho `PDEVCOMP` para `FRSAID` (`store automem` / `append
automem`, `gan_2.prg:15414-15417`), atribui número/série de NF definitivos, e então:

1. Se `SFICHATEC` estiver preenchido (mecanismo legado morto, §7.5), fecha essa única ficha.
2. Senão, itera `PDEVFICHAT` filtrando pelo pedido (`gan_2.prg:15475-15523`) e fecha **cada** ficha
   vinculada — arquivamento `EATEC → EATEC_R`, `ASTATUS := "6"`, evento 15/20/23 conforme o
   `STIPDOC` da NF final (`gan_2.prg:15462-15470,15511-15519`).
3. Alimenta a tabela de relatório `FDEVFOR` (devoluções ao fornecedor) copiando de `PDEVFOR`
   (relatório pré-calculado, fora do escopo) — `gan_2.prg:15528-15558`.

O texto de defeito (`ADEF4`) da ficha arquivada recebe um append do tipo+número da NF final:
`padr(aRetEatec[1]:adef4,36)+c1+" no."+str(nNotaFiscal,6)+" em "+dtoc(date())` (`gan_2.prg:15446`) —
nota-se o `padr(...,36)` **truncando** o texto de defeito original para 36 caracteres antes de
concatenar, o que pode cortar observações de triagem mais longas sem aviso.

### 9.4 Impressão do PDC (`imprime_pdc.prg`) — não lida em profundidade

Confirmado apenas por grep que o texto literal impresso é `"P E D I D O   D E   D E V O L U C A O"` +
`"D E   C O M P R A"` (citado também na Fase 1). Conteúdo funcional não verificado nesta rodada — ver
§10.

---

## 10. Manutenções administrativas que **não passam** pelo log de auditoria

O menu de `manut_eatec.prg` cresceu ao longo do tempo com opções de correção pontual que **escrevem
diretamente na tabela via SQL/`REC_LOCK` sem chamar `GeraLogAt()`** — quebrando a garantia de que
"toda mudança de status/campo relevante está em `EATEC_LOG`":

- **`edita_serie_ficha()`** (`manut_eatec.prg:1712-1797`, PRB0040346, 08/05/2024) — altera
  `EATEC.ANSERIE` via `UPDATE` SQL direto. Registra apenas em um arquivo de log de texto local
  (`logtxt(..., 'manut_eatec_serieficha')`), não em `EATEC_LOG`. Exige apenas que o usuário exista em
  `GANSENHA` — **não checa nenhuma régua de permissão específica**, ao contrário de quase todas as
  outras opções sensíveis do mesmo menu (que checam `myat(sen_nome,_desenv)`).
- **`deleta_ficha_aprov()`** (`manut_eatec.prg:1804-1890`, MELH005, 06/03/2026) — apaga linhas de
  `EATEC_RE` (tabela de aprovações, fora do escopo de campos deste documento) via `DELETE` SQL direto.
  Esta **sim** checa uma régua dedicada (`_DEL_FICHA_APROV`, `manut_eatec.prg:1818`), mas também só
  loga em arquivo texto (`manut_eatec_delfichaaprv`), não em `EATEC_LOG`.
- **`manut_log()`/`EditaOBS()`** (`manut_eatec.prg:1898-2110`, MELH014, abril/2026 — **a alteração
  mais recente do arquivo**) — permite a um usuário **inserir manualmente** novas linhas em
  `EATEC_LOG` escolhendo evento (1-25) e texto livre, através de uma tela de edição de lista. O código
  de exclusão de linhas de log foi **implementado e depois comentado** (bloco `// Case nKey ==
  K_DEL ... // DELETE` totalmente inerte, `manut_eatec.prg:2010-2026` e `2079-2086`), deixando apenas
  a inserção ativa. Não há nenhuma verificação de sequência lógica (é possível inserir um evento "20 -
  Troca/Garantia emitida" no meio do histórico de uma ficha que nunca teve NF de troca emitida) nem
  régua de permissão dedicada — qualquer usuário com acesso ao menu principal (opção 11, "Manutencao
  de LOG") pode fabricar entradas de auditoria.
- **`alt_ficha.prg`** (rotina batch por CSV, `alt_nserie.csv`) — corrige número de série em lote sem
  nenhuma chamada a `GeraLogAt()` (confirmado: zero ocorrências de `GeraLogAt` no arquivo); o único
  rastro é o arquivo `alt_nserie.log`.

Em contraste, as rotinas batch de arquivamento (`del_ficha.prg`, `dupl_ficha.prg`) **fazem** chamar
`GeraLogAt()` corretamente (evento 2, status 10) além de escrever seu próprio arquivo de log — mostrando
que a disciplina de auditoria via `EATEC_LOG` não é uniforme entre as rotinas de manutenção do mesmo
domínio, e piora nas adições mais recentes (2024-2026).

### 10.1 Regras de proteção nas rotinas batch de arquivamento por CSV

`del_ficha.prg` (encerramento em lote via `del_nserie.csv`) e `dupl_ficha.prg` (dedup automático de
fichas duplicadas produto+série) compartilham três travas antes de arquivar:

1. Ficha deve existir (`"[01] -> Ficha Tecnica nao foi localizada"`, `del_ficha.prg:59`).
2. Ficha não pode estar "Em terceiros" (`AST_FICHA = 5`): `"[02] -> Ficha Tecnica consta como 'Em
   Terceiros'"` (`del_ficha.prg:64`).
3. Ficha não pode estar nas filiais protegidas `"63"` (CD Cajamar I) nem `cCdSpCaj3()` (CD Cajamar 3,
   filial `"05"`): `"[03] -> Ficha se encontra na filial 63/05"` (`del_ficha.prg:70,75`).

`dupl_ficha.prg` roda por confirmação interativa única (`"Confirma encerramento de fichas
duplicadas [s/n]? "`) e decide qual das fichas duplicadas manter com uma regra pouco intuitiva: se
todas as duplicatas têm o **mesmo** `AST_FICHA`, mantém a **primeira** (por `RECNO`) e arquiva o
restante; se os status **diferem**, ordena por `AST_FICHA + RECNO` e mantém a **última** (presume-se a
mais avançada no fluxo) (`dupl_ficha.prg:56-63,95-140`) — regra de desempate não documentada em
comentário, só dedutível da lógica.

---

## Pontos que exigem validação humana antes de reescrever em Java

1. **Evento 16 nunca disparado (§6.4).** Confirmar com o time de negócio se o cancelamento de uma NF
   de Devolução de Compra (`DC`) deveria reabrir a ficha técnica automaticamente, ou se a recuperação
   manual (`RecuperarFicha`) é hoje o processo real aceito. Isso é crítico para não perder uma regra de
   negócio "esquecida" ao reescrever em Java.
2. **Inconsistência de `ASTATUS` entre os ramos Oracle/DBF em `MovResolvidos()` (§7.1)** — "1" vs
   "10" para a mesma ação. Confirmar se `EATEC_R.ASTATUS` é hoje consultado por algum relatório/BI que
   dependa desse valor específico, ou se pode ser normalizado livremente na reescrita.
3. **Ausência de `GeraLogAt()` no arquivamento via WMS no ramo Oracle (§7.2)** — fichas fechadas por
   saída física da rua D não deixam evento de log. Decidir se a reescrita deve corrigir isso (sempre
   gravar log) ou preservar o comportamento atual por compatibilidade de relatórios históricos.
4. **`SFICHATEC` como código morto de 2012 (§7.5)** — confirmar com o DBA/negócio se ainda existem
   linhas históricas de `PDEVCOMP` com `SFICHATEC` preenchido (pré-migração para `PDEVFICHAT`) antes de
   decidir se o bloco pode ser eliminado sem migração de dados prévia.
5. **Rotinas sem trilha de auditoria em `EATEC_LOG` (§10)** — `edita_serie_ficha()`,
   `deleta_ficha_aprov()`, `alt_ficha.prg`, e a inserção manual livre em `manut_log()`/`EditaOBS()`.
   Esta última (MELH014, implantada em abril de 2026, ou seja, muito recente) é a mais sensível: permite
   fabricar eventos de auditoria sem nenhuma validação de coerência com o histórico real. Recomenda-se
   decisão explícita do time de negócio/compliance sobre se esse comportamento deve ser reproduzido no
   sistema novo ou se é uma falha a ser corrigida (ex.: exigir motivo obrigatório e registrar
   quem/quando fez a correção manual em um campo de auditoria imutável).
6. **Orçamento aprovado por qualquer usuário sem segunda assinatura (§4).** Confirmar se existe alçada
   de valor ou exigência de aprovador diferente do lançador em algum controle fora do GAN (ex.: workflow
   de e-mail/ERP financeiro) antes de assumir que a falta de gate no código é intencional.
7. **`ass_tec()` não lida integralmente** (§2.3 cobre ~700 das ~1.000 linhas da função) — o restante
   trata impressão de etiqueta, fechamento de tabelas temporárias e casos de borda de EQ que não foram
   aprofundados. Releitura completa recomendada se a reescrita for tocar o fluxo de criação automática
   de ficha a partir de documentos de entrada.
8. **`inv_ficha.prg`/`inv_nserie.prg` (inventário de fichas por número de série, ~2.350 linhas
   somadas) não foram lidos** nesta rodada — apenas a lista de funções via grep. Se o módulo de
   inventário físico for parte do escopo de reescrita, é necessária uma leitura dedicada.
9. **`imprime_pdc.prg`, `ajusta_nfe_tz.prg` e a maior parte de `emiss_nfcompl_new.prg`/`res_tecn.prg`
   fora dos trechos citados não foram lidos em profundidade.** `ajusta_nfe_tz.prg` em particular
   (mencionado na Fase 1 como "ajuste de timezone/dados fiscais do PDC") não teve nenhuma linha
   revisada nesta análise — recomenda-se leitura dedicada antes de assumir que os valores fiscais do
   PDC descritos em §9.1 são o cálculo final e definitivo.
10. **Duplicação de código entre `ganlib3.prg`, `ganlib3_new.prg`, `ganlib3_old.prg` e
    `ganlib3_old_090926.prg`** (as quatro variantes contêm as mesmas funções `grava_dados_*` em
    posições de linha quase idênticas). Não foi possível confirmar nesta análise qual arquivo está
    efetivamente em produção (presume-se `ganlib3.prg`, sem sufixo, por convenção do restante do
    projeto) — confirmar antes de tratar os arquivos `_new`/`_old` como mortos/removíveis.
