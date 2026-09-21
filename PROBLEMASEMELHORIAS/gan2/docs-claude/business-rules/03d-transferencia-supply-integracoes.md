# Regras de Negócio: Transferência entre Filiais, Supply Chain e Integrações de Estoque

> Reconstruído por engenharia reversa do código-fonte xHarbour/Harbour do sistema GAN
> (`PROBLEMASEMELHORIAS/gan2`), sem acesso a DDL. Cobre o domínio já mapeado em dados em
> [`data-model/04-estoque-movimentacao-wms.md`](../data-model/04-estoque-movimentacao-wms.md)
> (tabelas `ESTOQ`, `EMOVIMTO`, `ESTOQRES`, `TRANSFEXT`, `TRANSFINT`, `EGRPMAT`, `EINV`, `HEX_EST`).
>
> Arquivos lidos integralmente: `lib_supply.prg`, `re_1_carrega_re_estoq.prg`,
> `re_2_carrega_retorno_bitsys.prg`, `re_4_lancar_ixiy.prg`, `rot_dir1.prg`,
> `ss_gan_menu_logistica.prg`. Arquivos avaliados por amostragem dirigida por grep (por serem
> muito grandes para leitura integral): `gan_supply.prg` (25.169 linhas), `gera_nota.prg`
> (3.520 linhas), `ganlib1-6.prg` (60-90 mil linhas cada — apenas funções localizadas por
> `grep -nE "^(STATIC )?FUNCTION "` e por busca de uso de `TRANSFEXTCD`/`TRANSFINTCD` foram lidas
> no corpo). `ger_ejur.prg` foi avaliado e **não pertence a este domínio** (ver seção final).
>
> Toda regra cita a fonte (`arquivo.prg:linha`); toda dedução sem confirmação explícita no
> código está marcada **[INFERÊNCIA]**. Mensagens de erro/alerta são citadas literalmente.

---

## 1. Visão geral do fluxo de transferência física entre filiais/CD

A engine central de geração de transferências programadas (reposição via MRP/planejamento de
demanda) é a `Procedure MRP_GeraTransf(dDtProc, cAlias_sup, lOracleMRP)` em `lib_supply.prg:24`.
Ela processa uma tabela temporária de cálculo (`MRP_CALC` ou `TMPSNOP`, conforme o parâmetro
`cAlias_sup`) contendo, para cada CD de origem (`cd`) e data de processamento (`dtproc`), a lista
de produtos/quantidades a transferir para cada filial de destino.

**Passo a passo do fluxo (lib_supply.prg:129-592):**

1. **Seleção do lote a processar** — filtra a tabela de cálculo por `dtproc` (índice 2) e depois
   agrupa por CD de origem (`ffir := (cAlias_sup)->cd`) e, dentro do CD, por filial de destino
   (chave `dtproc+cd+filial`). `lib_supply.prg:129-142`.
2. **Determinação da filial de destino real** — chama `FilPonte(ffir, filial, @cCliente, @cFil_Dest)`
   (ver seção 2, "filial ponte"); se não houver ponte, o destinatário é a própria filial via
   `GetFilialScadGer()`. `lib_supply.prg:146-150`.
3. **Determinação da transportadora** — `ret_transp(ffir, ffir_dest)`; se o cadastro de
   transportadora (`scadger`) retornar nome vazio, força a transportadora `'FASTSHOP'` (frota
   própria). Se o cliente for pessoa jurídica contribuinte em UF diferente da origem
   (`IsContribuinte(...) .and. _chuf<>scadcid->duf`), troca a transportadora por
   `RetCodTransp_Interestadual(...)`. `lib_supply.prg:154-168`.
4. **Verificação de cadastro de linha/CD** — se o par CD+linha de negócio não estiver cadastrado
   em `cad_snop`, a linha do MRP recebe a mensagem de log
   `"CD e Linha de negocio nao cadastrados|"` e é pulada (campo `msg_log`, não abortando o lote
   inteiro). `lib_supply.prg:202-208`.
5. **Definição do tipo de movimento fiscal da transferência** — regra do "Regime Especial":
   - Se `lGoLiveReg()` estiver ativo e a origem for CD `"63"` ou `"2F"` (ou destino `"2G"` — CD ES
     e-commerce X4), o código de movimento é `"TZ"` (regime especial).
   - Caso contrário, o código padrão é `"TS"` (transferência-saída padrão).
   `lib_supply.prg:236-248`.
6. **Verificação de disponibilidade de estoque na origem** — `Qtdade_Estoque_Filial(nfir, cd,
   produto, "A", qtde_trans, @cBox)` (ver seção 4). Só monta a linha da nota se houver saldo
   disponível na rua informada (rua `"A"` — padrão para o item "solto"); senão marca
   `msg_log := "SEM ESTOQUE|"` e pula o item, sem abortar o restante do lote.
   `lib_supply.prg:259, 314-317, 380-386, 447-452`.
7. **Ramificação — conjunto (kit) x produto simples**: se `mat->mtip == "A"` (produto do tipo
   "Conjunto"), a rotina explode a estrutura via `ECADSTRU` (Oracle, `QueryH` na tabela
   `ecadstru`) ou via a tabela DBF legada `STRU`, multiplicando a quantidade do conjunto pela
   quantidade de cada componente (`hReg:sapl`/`stru->sapl`) e validando estoque de **cada
   componente** individualmente. `lib_supply.prg:319-467`.
8. **Transferência para "Rua I" (uso interno) x transferência fiscal para outra filial**:
   - Se `filial == "II"`, a mercadoria **não gera nota fiscal** — é apenas realocada
     fisicamente para a rua `"I"`, box `"01"`, via `Pega_Transf("TV", produto, "A", cBox, "I",
     "01", qtde_trans, .t.)` (movimentação interna de locação, não interfilial — ver seção 5).
     O registro do MRP recebe `serie := "TV"` como marca de que foi tratado.
   - Caso contrário, a linha entra na nota fiscal de transferência (arrays `AV`/`AV1`.../`AV9`),
     lotada em até 10 itens por nota (`If ix >= 10 THEN lEmitirNota := .t.`).
   `lib_supply.prg:260-264, 297-299, 463-466`.
9. **Definição do CFOP da nota** — se a UF de destino for diferente da UF de origem
   (`_chuf#ret_chuf(ffir_dest)`), CFOP `"6152"` (transferência interestadual). Se for a mesma UF
   e houver item com Substituição Tributária e item sem (misto), CFOP `"5409"`; caso contrário
   `"5152"` (transferência dentro do estado). `lib_supply.prg:500-509`.
10. **Emissão da nota fiscal de transferência** via `NF_OUTRAS('* Transferencia entre filiais MRP
    Interno', cNop, ..., cCodMov /* "TS" ou "TZ" */, ...)` — função de emissão padrão de "Nota
    Diversas" usada em todo o sistema (não lida neste levantamento; implementada em `ganlib*`).
    Após a emissão, se houver filial de destino via ponte (`cFil_Dest` não vazio), grava
    `frsaid->sfil_dest := cFil_Dest` para registrar a filial final de entrega mesmo quando a nota
    foi emitida contra o CD-ponte. `lib_supply.prg:512-537`.
11. **Baixa/atualização do lote MRP**: grava `notafiscal`/`serie` no registro processado do MRP e,
    quando `lOracleMRP .and. lTabMRP`, copia o registro para `mrp_calc` (staging Oracle) com
    `sr_recno := -1`, e no final do processamento em lote copia os registros que **não** geraram
    nota (`sr_recno = 0`) também para `mrp_calc`, preservando rastreabilidade de todo o lote
    processado, inclusive dos itens sem nota. `lib_supply.prg:548-567, 577-591`.

**Ponto que precisa de validação humana:** a rotina cria/atualiza registros em `ESTOQ`/`QLOC`
diretamente com `Replace` (sem passar pelo motor central de `EMOVIMTO`) apenas quando o registro
ainda não existe na filial de destino (`lib_supply.prg:479-496`) — isso parece ser apenas a
criação do "esqueleto" do registro de saldo (zerado) para a filial/produto, não uma baixa de
estoque; a baixa real deve ocorrer dentro de `NF_OUTRAS` (não lida). **[INFERÊNCIA]**: confirmar
com o time se `NF_OUTRAS` sempre gera o correspondente `EMOVIMTO` de saída (`MFUNC='S'`,
`MDOCTIP` do tipo de nota) na origem, e se a entrada no destino só ocorre no **recebimento**
(conferência) da transferência, e não na emissão. O código de `lib_supply.prg` não mostra o lado
"entrada" da transferência (isso ocorreria em outra rotina de recebimento de TS/TD, fora do
escopo lido).

Fonte: `lib_supply.prg:24-642` (função `MRP_GeraTransf` e `PegaEmailRegua`).

---

## 2. Regra de "Filial Ponte" (roteamento via CD-hub)

Antes de uma transferência ser emitida, o sistema decide se ela deve ser roteada através de um
CD intermediário ("ponte"), em vez de ir direto da origem ao destino. Essa decisão é centralizada
na função `FilPonte(pFil, pFil_Dest, pVarCod, pVarFlDs, pRegraTD, cCodprod, dDtRef, nSemPonte,
lSemPonte)` em `ganlib1.prg:69803`.

A lógica é uma cascata de regras **hardcoded** por região/CD de origem-destino, por exemplo:

- Transferência do CD SP para filiais do RJ (exceto a própria filial `"25"`) é roteada pela
  filial-ponte `"U000026"` — CD **PAVUNA-RJ**. `ganlib1.prg:69828-69838`.
- Transferência do CD SP para filiais de MG (exceto `"61"`/`"83"`) é roteada por `"U000062"` — CD
  **Contagem-MG**. `ganlib1.prg:69841-69850`.
- Transferência do CD SP para filiais do DF (exceto `"66"`) é roteada por `"U000067"` — CD
  **Brasília-Taquatinga**. `ganlib1.prg:69853-69856`.
- Transferência de `_FILESTREG` para CDs BA/PE (`_PONTE_CDPB`) é roteada pela CD PB (14), sujeito
  a `GoLiveCDPB(dDtRef)` (regra só vale a partir da data de "go-live" do CD Paraíba).
  `ganlib1.prg:69859-69868`.
- Regra simétrica de retorno: transferência do CD PB para a sub-filial de SP também passa pelo CD
  63. `ganlib1.prg:69870-69873`.
- Transferência de qualquer filial de MG (exceto `"61"`/`"83"`, e exceto a própria `"6E"` — CD
  Extrema) para outra filial é roteada por Contagem-MG. `ganlib1.prg:69876-69885`.
- Transferência de qualquer filial do DF (exceto `"66"`) é roteada por Brasília-Taquatinga.
  `ganlib1.prg:69888-69891`.

**Descomissionamento em andamento (achado relevante para a reescrita):** desde 2024/2025
(demandas `DMND0001699` e `DMND0001798`), foi introduzido um mecanismo de **desligamento
seletivo** da regra de ponte por rota (par origem+destino), controlado pelo parâmetro de sistema
(`regua`) `_SEMPONTEDMND0001699`, com três modos controlados pelo parâmetro `nSemPonte`:
- `nSemPonte == 0` (padrão/default): mantém a ponte (comportamento histórico).
- `nSemPonte == 1`: se a rota constar em `_SEMPONTEDMND0001699`, transfere **sem ponte**, sem
  perguntar ao usuário.
- `nSemPonte == 2`: se a rota constar em `_SEMPONTEDMND0001699`, pergunta ao usuário
  `"Deseja realizar essa transferencia usando PONTE?"`; se a resposta for "não", transfere sem
  ponte.
`ganlib1.prg:69817-69885` (repetido em cada bloco regional).

Isso indica que a malha de CDs-ponte está sendo desativada rota a rota, provavelmente porque
novos CDs regionais (Contagem, Taquatinga, Paraíba, etc.) passaram a operar recebimento direto.
**Ponto que precisa de validação humana**: ao reimplementar, não codificar as rotas de ponte como
regra permanente — confirmar com o time de logística quais rotas **ainda** usam ponte hoje
(valor atual de `_SEMPONTEDMND0001699`) antes de decidir se a regra deve ser portada como
configuração ou removida.

Fonte: `ganlib1.prg:69803-69990` (corpo completo não lido além da amostra acima — a função
continua com mais blocos regionais não transcritos).

---

## 3. SLA de transferência entre filiais (`TRANSFEXT`/`TRANSFINT`)

### 3.1 Correção de nomenclatura de tabela

O documento de modelo de dados já registra `TRANSFEXT`/`TRANSFINT` como nomes lógicos das
tabelas de parâmetro de SLA. A leitura das rotinas de manutenção confirma que os **nomes físicos
reais no Oracle são `TRANSFEXTCD` e `TRANSFINTCD`** (sufixo `CD`), tanto nos `SELECT`/`INSERT`/
`UPDATE` quanto no alias de workarea (`TransfExt`/`TransfInt`, sem o sufixo).
`ganlib3.prg:73718-73981` (função `edita_transfExterna`) e `ganlib3.prg:70700-70920` (função
`edita_transfinterna`). **Recomenda-se corrigir o nome físico no documento de modelo de dados.**

### 3.2 Estrutura real dos campos "Dias" — correção importante ao modelo de dados

A leitura do código de edição mostra que `DiasColeta`, `DiasRecebe` (== `DiasRecebe`, grafado
"DiasRecebe" no banco mas rotulado como "Dias para Entrega" na tela — ver nota abaixo) e
`DiasUtil` **não são contadores numéricos simples** como o documento de modelo de dados havia
inferido — são strings de até 7 caracteres, cada caractere sendo um dígito `1`-`7` que representa
um dia da semana habilitado (convenção Harbour: `dow()` retorna `1`=Domingo...`7`=Sábado). A tela
de cadastro apresenta 7 checkboxes S/N (um por dia da semana, colunas "DOM SEG TER QUA QUI SEX
SAB") e, ao salvar, concatena os dígitos dos dias marcados como "S" nessa string.
`ganlib3.prg:73868-73946` (campos `avDiaSemCol`/`avDiaSemEnt`/`avDiaSemUtl` — trio de arrays
booleanos por dia da semana — convertidos para string de dígitos em `cReguaDiasOk`/
`cReguaDiasEntOk`/`cReguaDiasUtil` antes do `INSERT`/`UPDATE`).

Já **`DiasEntreg`** (rotulado na tela como **"Prazo de Transferência"**, `nDiasTransf`, com
`Pict "99"`, validado `> 0`) e **`DiasTransf`** (rotulado como **"Prazo de Entrega no Destino"**,
`nDiasRec`, também `Pict "99"`, validado `> 0`) **são, de fato, quantidades inteiras simples de
dias** (prazo em dias corridos), e não dias da semana. **Atenção**: os nomes de campo no banco
(`DiasEntreg`/`DiasTransf`) estão **invertidos** em relação ao rótulo exibido na tela de cadastro
— na tela, o rótulo "Prazo de Entrega no Destino" está ligado à variável `nDiasRec`, que é salva
no campo `DiasEntreg`; e o rótulo "Prazo de Transferência" está ligado a `nDiasTransf`, salvo no
campo `DiasTransf`. Ou seja, a nomenclatura dos campos no banco (`DiasEntreg`, `DiasTransf`)
efetivamente corresponde aos rótulos (é consistente), mas o documento de modelo de dados descrevia
esses campos como "Dias de transporte"/"Dias para entrega" com significados possivelmente
trocados — **recomenda-se validar com o time de negócio o significado exato de cada prazo antes
de portar para o novo sistema**, citando exatamente:
- `DiasTransf` = "Prazo de Transferência" (tempo de trânsito entre CDs).
- `DiasEntreg` = "Prazo de Entrega no Destino" (tempo adicional até a entrega final no destino).
`ganlib3.prg:73750-73751, 73802-73803, 73892-73893`.

**Resumo revisado da estrutura de `TRANSFEXTCD`/`TRANSFINTCD`:**

| Campo | Tipo real | Significado confirmado |
|---|---|---|
| `FilOrigem` | CHAR(2) | Filial/CD de origem |
| `FilDestino` | CHAR(2) | Filial/CD de destino |
| `DiasColeta` | CHAR(≤7), dígitos 1-7 | Dias da semana em que há **coleta** habilitada |
| `DiasRecebe` | CHAR(≤7), dígitos 1-7 | Dias da semana em que há **entrega/recebimento** habilitado (rótulo de tela: "Dias para Entrega") |
| `DiasUtil` | CHAR(≤7), dígitos 1-7 | Dias da semana considerados **úteis** para o cálculo de prazo |
| `DiasTransf` | NUMBER (inteiro, dias corridos) | **Prazo de Transferência** (trânsito entre CDs) |
| `DiasEntreg` | NUMBER (inteiro, dias corridos) | **Prazo de Entrega no Destino** |
| `HoraCorte` | CHAR "99:99" | Somente `TRANSFEXTCD` — horário limite para expedição no mesmo dia |
| `Transp` | CHAR — código de `SCADGER` | Somente `TRANSFEXTCD` — transportadora responsável pela rota |

`ganlib3.prg:73722-73981` (externa) e `ganlib3.prg:70700-70920` (interna — sem `HoraCorte`/
`Transp`, confirmando a inferência do modelo de dados de que a interna não usa transportadora
terceirizada).

### 3.3 Validações de cadastro (mensagens literais)

Ao incluir um novo par origem→destino em `TRANSFEXTCD`:
- Não pode haver duplicidade do par origem+destino: `"Codigo ja cadastrado!!!"`.
- Origem não pode ser igual a destino: `"Codigo da Origem igual ao do Destino !!!"`.
- Regra específica do CD 14 (Paraíba): se a origem for o CD Paraíba, o destino (por UF) precisa
  constar da tabela `ABAST_UF_CDORIGEM`; senão `"Filial Nao Permitida !"`.
- O destino precisa ser CD ou "Loja-CD" (parâmetro `_filcd`); senão
  `"A filial destino deve ser CD ou Loja-CD!!!"`.
- Para caracterizar transferência **interestadual** (regra do Regime Especial), a UF do destino
  não pode ser SP; senão `"A UF de destido deve ser diferente de SP!"` (erro de digitação
  original: "destido" em vez de "destino" — preservado aqui por fidelidade ao código-fonte).
- Prazo de entrega (`nDiasRec`) e prazo de transferência (`nDiasTransf`) devem ser `> 0`.
- O horário de corte não pode ficar vazio: `"Nao foi definido um horario de corte."`.
- A transportadora informada precisa existir em `SCADGER` (busca por código + validação de tela).

Em `TRANSFINTCD` as mesmas duas primeiras validações de duplicidade/auto-referência se aplicam,
mas **não há** validação de UF-diferente-de-SP nem de tipo de filial destino, nem exigência de
horário de corte/transportadora — reforçando que a transferência "interna" é tratada como
operação de malha própria, sem as restrições fiscais/logísticas da externa.

Fonte: `ganlib3.prg:73808-73911` (INC de `TRANSFEXTCD`) e `ganlib3.prg:70785-70852` (INC de
`TRANSFINTCD`). Observação: as mesmas funções também existem replicadas em `ganlib3_new.prg`,
`ganlib3_old.prg` e `ganlib3_old_090926.prg` — aparentam ser versões históricas/snapshot do mesmo
código, não lidas em detalhe (fora do escopo). **[INFERÊNCIA]**: confirmar qual dessas cópias está
ativa em produção antes de tomar `ganlib3.prg` como única fonte de verdade.

### 3.4 Como o SLA é efetivamente consumido — cálculo de data prevista

O SLA cadastrado em `TRANSFEXTCD`/`TRANSFINTCD` não é usado apenas para exibição — ele alimenta o
motor de cálculo de **data prevista de entrega ao cliente final** (não somente a data de chegada
do produto no CD). A função `busca_transf_interna(cFilialOrig, cEstoqCd, lInterEstadual)` em
`ganlib4.prg:25609-25623` faz o `SELECT DIASCOLETA, DIASTRANSF, DIASRECEBE, DIASENTREGA, DIASUTIL
FROM TRANSFEXTCD/TRANSFINTCD WHERE FILORIGEM = ? AND FILDESTINO = ?` (a tabela escolhida conforme
o flag `lInterEstadual`), e o resultado é usado por `trata_entrega(...)` (`ganlib4.prg:25705` —
função extensa, "forma uma casca para determinar a data de entrega", parte da funcionalidade
identificada no código como "**Lei da Entrega**", demanda `RFS1120`) para compor a data de entrega
prometida ao cliente quando o produto precisa ser transferido de um CD para outro antes de chegar
à filial/cliente.

O algoritmo de conversão dos dígitos de dia-da-semana em datas de calendário está em
`calc_faixa_dias_semana(dDataBase, dDataCalc, cDiasSemana, nTamanhoFaixa, lFiltraCaled,
hDadosFinal, lColeta, lViaTS, lPulaPrimeira)` (`ganlib4.prg:25274-25343`, com uma variante mais
nova `calc_faixa_dias_semana_2` em `ganlib5.prg:16469` e uma reversa `calc_faixa_dias_semana_reverse`
em `ganlib4.prg:27748`): percorre dia a dia a partir de `dDataCalc`, testando se o dígito do dia da
semana atual (`dow(dDataCalc)`) está contido na string `cDiasSemana` (ex.: `"23456"` = padrão
default, Segunda a Sexta, já que `dow()` retorna `2`=Segunda...`6`=Sexta) e, quando
`lFiltraCaled` está ativo, também descarta feriados logísticos via `ehferiadologistico(cEstoq,
nCodCid, dDataCalc, lFlag)`, até acumular `nTamanhoFaixa` datas válidas. `ganlib4.prg:25281-25343`.

Isso confirma, para efeito de reimplementação: **o "prazo de X dias" do SLA não é somado
ingenuamente à data corrente** — o sistema calcula, dia a dia, quais datas de calendário caem em
um dia da semana habilitado (`DiasColeta`/`DiasRecebe`/`DiasUtil`) e que não sejam feriado
logístico, e usa essa "faixa" de datas válidas para posicionar coleta, trânsito e entrega.
**[INFERÊNCIA] ponto que precisa de validação humana**: o levantamento não chegou a ler o corpo
completo de `trata_entrega` (função muito extensa, milhares de linhas, parte de um subsistema mais
amplo de "Lei da Entrega"/agendamento de entrega ao cliente) para confirmar exatamente como
`DiasTransf`/`DiasEntreg` (os dois prazos em dias corridos) se combinam com as faixas de dias da
semana calculadas — recomenda-se leitura dedicada de `trata_entrega` antes de reimplementar o
cálculo fim-a-fim de prazo de entrega envolvendo transferência.

### 3.5 Transportadora por rota — regras auxiliares

- `ret_transp(cFilOrig, cFilDest)` (`ganlib1.prg:70116`) — resolve a transportadora padrão de uma
  rota origem→destino (não lida em detalhe; consumida em `lib_supply.prg:154` e outros pontos).
- `RetCodTransp_Interestadual(cCodTransp, cFilDestino)` (`libregime.prg:8363`) consulta
  diretamente `SELECT TRANSP FROM TRANSFEXTCD WHERE FILORIGEM = ? AND FILDESTINO = ?`
  (`libregime.prg:8366`) — ou seja, quando a transferência é interestadual e o cliente é PJ
  contribuinte, o transportador efetivo da nota passa a ser o cadastrado no SLA de transferência
  externa da rota, e não o transportador "genérico" da filial. Isso é consistente com o passo 3
  do fluxo da seção 1.
- `RetCodTransp_FrotaPropria(cFilial)` (`ganlib4.prg:39747`) — não lida em detalhe; sugere
  existir uma terceira via de resolução de transportadora por frota própria da filial.
  **[INFERÊNCIA]**.

---

## 4. Verificação de disponibilidade de estoque de origem

A função `Qtdade_Estoque_Filial(nEmp, cFil, cCod, cRua, nQteRec, cBox, lRIA)` (`ganlib4.prg:3704`)
é o *gate* de disponibilidade chamado antes de qualquer emissão de transferência (usada tanto em
`lib_supply.prg` quanto em `gan_supply.prg`). Ela:

1. Busca em `ESTOQLOC` (alias `QLOC`, ou via `Query()`/SQL quando `IsTableOracle("estoqloc")`) os
   registros de `nEmp+cFil+cCod` filtrados por rua (`lrua`), somando `lqte_atu` e descontando
   as reservas/bloqueios **não-negativos** de cada linha: `nQtdDisp := lqte_atu -
   IIf(lbloq1<0,0,lbloq1) - IIf(lbloq2<0,0,lbloq2)`. `ganlib4.prg:3760, 3786`.
2. Se `nQteRec` (quantidade requisitada) for informado (`>0`), procura a **primeira** linha de
   localização (rua/box) cujo saldo disponível `nQtdDisp` seja suficiente
   (`nQteRec<=nQtdDisp`) — não soma disponibilidade de boxes diferentes para uma mesma exigência
   de quantidade, apenas retorna o primeiro box com saldo suficiente sozinho, devolvendo esse box
   por referência (`@cBox`). `ganlib4.prg:3762-3767, 3789-3793` (uso completo do trecho `.and.`
   não totalmente lido).
3. Ruas "especiais" (parâmetro `_ruaesp`) são ignoradas quando a busca não é filtrada por uma rua
   específica (`!empty(cRua) .or. at(hRegtp:lrua,_ruaesp)=0`), evitando computar como "disponível"
   estoque fisicamente separado (ex.: rua de avaria/demonstração) quando a consulta é genérica.
   `ganlib4.prg:3758, 3784`.
4. Regra específica do **CD Extrema** (`cFil == "6V"`): a filial de estoque real consultada é
   sempre a `"14"`, e quando `lRIA` está ativo a função soma disponibilidade das ruas `"T"` **e**
   `"X"` (duas iterações), enquanto no caso normal considera apenas a rua `"T"`. Comentário do
   autor no próprio cabeçalho da função: *"RIA - para CD extrema neste ponto para ressuprimeito
   deve-se considerar rua T e X, nos outros casos somente T"* (sic, com erro de digitação
   "ressuprimeito"). `ganlib4.prg:3713, 3726-3730, 3736-3741`.

**[INFERÊNCIA]**: a regra de "primeiro box com saldo suficiente" (sem fracionar entre boxes)
implica que uma transferência pode falhar por disponibilidade mesmo que a soma de vários boxes
seria suficiente — validar com o time se esse é o comportamento desejado (parece proposital, dado
que o box escolhido é também usado para saber de onde fisicamente retirar a mercadoria).

---

## 5. Relocação física interna (rua/box) — `PEGA_TRANSF`

Distinta da transferência fiscal entre filiais, existe uma movimentação puramente física de
relocação de mercadoria entre ruas/boxes **dentro da mesma filial/CD**, implementada em
`FUNCTION PEGA_TRANSF` (`ganlib2.prg:3383`). É a função chamada por `lib_supply.prg:261` (com o
código `"TV"`) quando o MRP decide mover um produto para a rua de uso interno `"I"` em vez de
gerar nota fiscal de transferência para outra filial (ver passo 8 da seção 1).

Pontos relevantes identificados (leitura parcial, função extensa e fortemente orientada a tela):
- Parâmetros incluem rua/box de origem e destino, quantidade, e um flag `lSomenteTransfere` que,
  quando ativo, pula a interação de tela e usa os valores já informados por parâmetro (uso
  automatizado, como em `MRP_GeraTransf`). `ganlib2.prg:3384, 3439-3442`.
- Quando não é chamada em modo silencioso, apresenta uma tela "TRANSFERENCIA ENTRE LOCACOES" para
  o operador digitar rua/box de origem e destino manualmente, com validação de rua permitida
  (`ELOCAL`) e mensagens de erro como `"Nao e permitida a Transferencia da Rua Escolhida!"`
  quando a filial está sujeita a WMS/SAP (`_WMSSAPFIL`) e a rua não está entre as permitidas
  (`_WMS_RUASGAN`/`_WMS_RUASGANINT`). `ganlib2.prg:3444-3465`.
- Chama `ValidaMovtoTV(pc1, pc3)` e `ValidaRuaGoldenFriday(pc1, pC3, sen_nome)` como validações
  adicionais de rua — sugerindo que existem regras sazonais especiais (nome "GoldenFriday" —
  provavelmente Black Friday) que restringem movimentações de rua em datas de pico de venda.
  **[INFERÊNCIA]** quanto ao efeito exato dessas funções (não lidas).

Fonte: `ganlib2.prg:3383-3472+` (corpo completo da função não lido — é extensa; a leitura foi
direcionada ao trecho de entrada de parâmetros e à primeira tela).

---

## 6. Desvalorização de estoque / lançamento IX-IY (rotina histórica "Regime Especial" 2015)

Um conjunto de três rotinas independentes (`re_1_carrega_re_estoq.prg`,
`re_2_carrega_retorno_bitsys.prg`, `re_4_lancar_ixiy.prg`) implementa um processo **pontual e
histórico** (datado de agosto/dezembro de 2015, comentário explícito *"Simulacao com o mes de
AGOSTO/2015"*, `re_1_carrega_re_estoq.prg:19`) de **desvalorização de estoque** a partir de um
arquivo de retorno de um parceiro externo chamado **BITSYS** (provavelmente uma empresa de
liquidação/leilão de estoque obsoleto — não confirmado). Documenta-se aqui porque revela e
confirma o propósito de vários campos de `ESTOQ`/auxiliares que o modelo de dados havia marcado
como **[INFERÊNCIA]** (`SLD_ORIG/NOVO`, `VLR_ORIG/NOVO`, `MED_ORIG/NOVO`, `VLR_DESVAL`).

**Passo 1 — `re_1_carrega_re_estoq.prg` (função `re_1_carrega_re_estoq`):** carrega uma tabela
auxiliar `RE_ESTOQ` (fora do escopo de tabelas documentado no modelo de dados) a partir de um
snapshot mensal de `ESTOQ` de agosto/2015, filtrado pela filial `"63"`, copiando:
`RE_ESTOQ.SLD_ORIG := ESTOQ.EQTE_INI`, `MED_ORIG := EMED_INI`, `VLR_ORIG := EVR_INI`. Confirma que
`SLD_ORIG`/`MED_ORIG`/`VLR_ORIG` = saldo, preço médio e valor **originais** (antes da
desvalorização), copiados do saldo de fechamento mensal de `ESTOQ`. `re_1_carrega_re_estoq.prg:2-38`.

**Passo 2 — `re_2_carrega_retorno_bitsys.prg`:** lê um arquivo texto delimitado por `;` (layout
documentado no rodapé do arquivo: `Filial;EAN;SKU;Descricao;Saldo;Val.Unit.;Val.Total`) fornecido
pela BITSYS, e para cada produto da filial `"63"` com valor de retorno (`Val.Total`) maior que
zero, **valida que o novo valor é obrigatoriamente menor que o valor original**
(`if nVlr_Novo <= RE_ESTOQ->VLR_ORIG`, com o comentário do próprio autor *"Tem que ser MENOR -
Alterar apos os testes"* — indicando que a validação foi propositalmente deixada permissiva
`<=` para fins de teste, com plano de trocar para `<` estrito depois; não é possível confirmar se
isso foi corrigido). Se o valor novo for maior ou igual ao original, emite o alerta literal
`"Valor igual ou maior que o ORIGINAL!"` seguido do valor. Se o produto do arquivo não constar em
`RE_ESTOQ`, emite `"Produto nao encontrado na tabela RE_ESTOQ!"`. Calcula
`MED_NOVO := VLR_NOVO / SLD_NOVO` (onde `SLD_NOVO` é copiado do saldo original, isto é, a
desvalorização **não altera a quantidade em estoque**, só o valor/custo médio) e
`VLR_DESVAL := VLR_ORIG - VLR_NOVO` (a perda de valor apurada). `re_2_carrega_retorno_bitsys.prg:44-77`.

**Passo 3 — `re_4_lancar_ixiy.prg` (função `re_4_lancar_ixiy`):** para cada produto com
`VLR_DESVAL > 0`, valida consistência tripla de saldo entre `RE_ESTOQ.SLD_NOVO`,
`ESTOQ.EQTE_ATU` e a soma de `ESTOQLOC.LQTE_ATU` (mensagens `"Saldo divergente (ESTOQ x
ESTOQLOC)!"` e `"Saldo divergente (ESTOQ x RE_ESTOQ)!"` e `"Estoque nao econtrado (ESTOQ)!"` —
erro de digitação original preservado). Se tudo bate, para cada localização física
(`ESTOQLOC`) com saldo positivo, lança em `EMOVIMTO` **um par de movimentos na mesma rua/box, na
mesma data de referência (`31/12/2015`), com o mesmo documento fictício (`MDOCN := 2015`,
`MDOCTIP := "IV"`, `MUSER := "REG.ESP."`)**:
- **`MMOV := "IY"`, `MFUNC := "S"` (saída)**, valorizado pelo preço médio **antigo**
  (`RE_ESTOQ->MED_ORIG * LQTE_ATU`) — baixa simbólica do estoque ao custo antigo.
- **`MMOV := "IX"`, `MFUNC := "E"` (entrada)**, valorizado pelo preço médio **novo**
  (`RE_ESTOQ->MED_NOVO * LQTE_ATU`) — reentrada simbólica pelo custo novo, mesma quantidade.

Ao final, atualiza `ESTOQ.EMED_ATU := MED_NOVO` e `ESTOQ.EVR_ATU := MED_NOVO * EQTE_ATU`.
`re_4_lancar_ixiy.prg:20-98`.

**Conclusão sobre o padrão "IX/IY":** não é um par de tipos de movimento genéricos e reutilizáveis
do catálogo `ECADMOV` (não foram encontradas outras referências a `"IX"`/`"IY"` como código de
movimento em nenhum outro `.prg` do sistema) — é um **padrão específico desta rotina pontual de
2015** para reavaliar o custo médio do estoque sem alterar a quantidade física, usando um par
saída-e-reentrada simbólico no mesmo dia/rua/box. **[INFERÊNCIA]**: o padrão em si (zerar e
relançar ao novo custo, via dois lançamentos opostos no mesmo dia) é conceitualmente reaproveitável
para qualquer futura rotina de reavaliação de custo médio, mas os códigos de movimento `"IX"`/`"IY"`
específicos provavelmente **não estão cadastrados permanentemente em `ECADMOV`** — teriam sido
criados ad-hoc só para essa campanha de 2015. Recomenda-se confirmar em produção se esses códigos
ainda existem no cadastro de tipos de movimento antes de reutilizá-los.

Fontes: `re_1_carrega_re_estoq.prg:1-39`, `re_2_carrega_retorno_bitsys.prg:1-93`,
`re_4_lancar_ixiy.prg:1-101`.

---

## 7. Ferramentas manuais de correção de `EMOVIMTO` (`ss_gan_menu_logistica.prg`)

Este arquivo é um menu de utilitários operacionais de logística usado pelo time de suporte
(sustentação) para corrigir manualmente o "livro-razão" de estoque quando a integração automática
falha. Acesso restrito por usuário (`myat(sen_nome,_SUSTAIN)`); se o usuário não estiver na lista
de sustentação, exibe `"Opcao desabilitada. Procure o setor de TI"` (para inclusão/exclusão de
`EMOVIMTO`) ou `"Procure o time de Logistica para analise de duplicidade e emissao de OM/OK"`
(para exclusão de devolução do relatório de estoque). `ss_gan_menu_logistica.prg:74-86`.

### 7.1 Inclusão manual de nota no `EMOVIMTO` (`Incluir_nota_emovimto`, linha 178)

Permite lançar manualmente em `EMOVIMTO` uma nota que, por algum motivo, não gerou o lançamento
automático:
- **Para entrada (`E`)**: busca o "remito" em `ERENT` (`erent->(!dbseek("1"+lcFilial+Str(lnNota,9,0)))`
  → `"Remito nao encontrado"`); rejeita remitos do tipo `MD` com o alerta
  `"TIPO DE MOVIMENTO NAO PERMITID !"`; lê os itens de `ERECOMP` (conferência de recebimento, não
  `EREMAT_CP`/staging SAP) e, por item ainda não lançado (`emov->(!dbSeek(...))`), grava
  `EMOVIMTO` com `MFUNC := "E"`, `MDOCTIP := "NE"`, `MDOCN := erent->tdocext` (ou `tdocint` quando
  `ttipdoc='CM'`), valorizado pelo **preço médio móvel do item de recebimento**
  (`REMEDMOVEL * REQTE`), com trava explícita: se `REMEDMOVEL<1` (custo médio ainda não calculado),
  aborta com `'A MEDIA MOVEL NAO FOI CALCULADA, O PROCESSO NAO PODE SEGUIR'` (comentário associado:
  `INC0055663` — indício de um incidente de produção anterior causado por lançar `EMOVIMTO` com
  custo zerado). `ss_gan_menu_logistica.prg:263-391`.
- **Para saída (`S`)**: busca a nota em `FRSAID`/`FRSCOMP` e lança `EMOVIMTO` com `MFUNC := "S"`,
  `MDOCTIP := "NS"`, valorizado por `RSMEDMOVEL * RSQTE`. `ss_gan_menu_logistica.prg:393-499`.
- Existe ainda uma sub-opção de **lançamento de estorno/cancelamento** que gera um `EMOVIMTO`
  espelho com sinal invertido (`MQTE * -1`, `MVAL * -1`) a partir de um registro existente, com
  proteção contra duplicidade (`NOT EXISTS` checando se já existe o espelho negativo) — usada para
  registrar cancelamentos de entrada/saída sem apagar o histórico original. Toda inclusão manual é
  logada em arquivo de log próprio (`logtxt(..., "regcancelemovimto")`).
  `ss_gan_menu_logistica.prg:207-235`.

### 7.2 Exclusão manual de nota do `EMOVIMTO` (`Excluir_nota_emovimto`, linha 1120)

Localiza o(s) registro(s) de `EMOVIMTO` por filial+nota(+série para saída)+SKU via `SR_RECNO`;
exige que exista **exatamente um** registro correspondente — se houver mais de um, recusa com
`"Foi encontrado mais de um registro com a informacao. Verifique!"`; se não houver nenhum,
`"Nao foi encontrado registro com a informacao. Verifique!"`. A exclusão é logada em arquivo
próprio (`"exclusaoregistroemovimto"`). `ss_gan_menu_logistica.prg:1175-1224`.

**Ponto que precisa de validação humana**: a existência dessas duas ferramentas manuais (mais a
opção "Excluir nota DV Rel. estoque", que remove notas de devolução do relatório de
"devoluções sem estoque" via `edevprod`) evidencia que, na prática operacional, o processo
automático de geração de `EMOVIMTO` a partir de notas fiscais (`cor_nf_emovimto.prg`, fora do
escopo deste levantamento, documentado no modelo de dados) **falha ou fica pendente com
frequência suficiente** para justificar um menu de correção manual dedicado — vale investigar a
causa raiz dessas falhas ao desenhar o novo sistema, em vez de simplesmente portar a ferramenta de
correção manual.

Fonte: `ss_gan_menu_logistica.prg:1-1227` (arquivo lido integralmente).

---

## 8. Integração EDI de compras — Central de Compras / SAP (`gera_nota.prg`)

### 8.1 Escopo real do arquivo — achado importante

O cabeçalho do arquivo já se autodescreve: *"PROGRAMA DE IMPORTACAO, EXPORTACAO DE DADOS DE NOTAS
FISCAIS DE COMPRAS DO SAP — PROCESSA ARQUIVOS DE ENTRADA, DEVOLUCOES E TRANSFERENCIAS DO SAP PARA
O GAN"* (`gera_nota.prg:1-3`). A leitura confirma que **este arquivo não escreve diretamente em
`ESTOQ`, `ESTOQLOC` nem `EMOVIMTO`** — as aberturas de tabela (`tb("estoq")`, `tb("estoqloc")`,
`tb("emovimto")`, `tb("ecadstru")`) estão **comentadas/desativadas** em ambos os pontos de entrada
do programa (`gera_nota.prg:138-142` e `2265-2269`), e uma busca por `estoq`/`emov`/`qloc` no
corpo inteiro do arquivo (3.520 linhas, incluindo a grande função local `NF_OUTRAS_SAP`,
linha 2148) não retornou nenhuma ocorrência de leitura/gravação dessas tabelas.

O programa constrói e grava apenas os documentos fiscais/staging de compra:
- **`ERENT`** (cabeçalho do "remito"/nota de entrada) — gravado diretamente por `ent_manual`
  (`gera_nota.prg:1109-1175`) e por `Inclui_MC` (linha 1230, mesmo padrão).
- **`EREMAT_CP`** (itens do remito, staging de material vindo do SAP, **ainda não conferido
  fisicamente**) — gravado item a item logo após o `ERENT`. `gera_nota.prg:1181-1225`.
- Quando o item do XML/EDI não tem código de material mapeável (`val(aNFDET[i,COD_PROD]) <= 0`),
  é gravado como material genérico `EID_MAT := 8888` e o detalhe descritivo vai para
  `EREMAT_IT` (tabela auxiliar de itens "sem código"). `gera_nota.prg:1191-1201`.

**Conclusão sobre o momento da baixa/entrada de estoque**: o "entra em `EMOVIMTO`" acontece **em
outra etapa do processo, fora deste arquivo** — a comparação com `ss_gan_menu_logistica.prg`
(seção 7.1) mostra que a rotina padrão de lançamento em `EMOVIMTO` lê de **`ERECOMP`** (itens
**conferidos** no recebimento), não de `EREMAT_CP` (itens ainda em staging, recém-importados do
SAP). Isso indica que existe uma etapa intermediária de **conferência física de recebimento**
(fora do escopo lido neste levantamento) que transforma `EREMAT_CP` em `ERECOMP`, e só então o
lançamento em `EMOVIMTO` (automático, provavelmente via `cor_nf_emovimto.prg`, documentado no
modelo de dados mas não lido aqui) ocorre. Isso é coerente com o campo `ESTOQ.NFPEND`
("Quantidade em NF pendente — recebimento a caminho") do modelo de dados: a mercadoria importada
via EDI fica contabilizada como "pendente", não como saldo físico disponível, até a conferência.
**[INFERÊNCIA] — ponto que precisa de validação humana**: recomenda-se leitura dedicada da rotina
de conferência de recebimento (transforma `EREMAT_CP`→`ERECOMP`) e de `cor_nf_emovimto.prg` antes
de reimplementar o fluxo de entrada por EDI, para confirmar esse encadeamento em 3 etapas
(staging SAP → conferência física → lançamento em `EMOVIMTO`).

### 8.2 Auto-cadastro de dados fiscais em `EGRPMAT` durante a importação

A função `ver_item_Egprmat(nCodigo, cDescricao, cNCM, cEAN, cUN)` (`gera_nota.prg:1412-1443`) é
chamada para **cada item** de uma nota importada do SAP que tenha código de material mapeado
(`gera_nota.prg:1189`). Ela confirma e detalha exatamente o papel de `EGRPMAT` já inferido no
modelo de dados:
- Se o código do produto (`nCodigo`, convertido para chave de 18 posições via
  `str(nCodigo,18)`) ainda não existe em `EGRPMAT`, **cria um novo registro**; se já existe,
  **atualiza** os campos vindos da nota do SAP.
- Grava `EDESCR` (descrição fiscal, limpa via `LimpaCar()`), `ENCM` (só se o NCM vindo do SAP for
  numérico válido: `val(sonumero(cNCM)) > 0`), `EEAN` (só se não vazio), `EUNC` (unidade
  comercial, default `"PC"` se vazia), e carimba `EUSUARIO := "SISTEMA"`, `EDATA := date()`,
  `EHORA := time()` — evidenciando que este é o **ponto de entrada automático (não manual)** mais
  provável para a maioria dos registros de `EGRPMAT` em produção: dados fiscais complementares de
  produtos comprados via Central de Compras/SAP que não têm cadastro completo em `MAT`/`ECADMAT`.
`gera_nota.prg:1412-1443`.

Isso confirma a regra de negócio: **quando o item de uma nota de entrada SAP não tem NCM/EAN/CEST
completos no cadastro principal de produto, o sistema usa (e mantém atualizado) o cadastro fiscal
alternativo `EGRPMAT`, alimentado automaticamente a cada importação EDI**, em vez de bloquear a
importação por falta de dado fiscal.

### 8.3 Tipos de movimento tratados pelo EDI e emissão de notas "diversas"

A função `imp_nt_sap(aNFCAB, aNFDET, cTpMVSAP, cFil, nNF_TM)` (`gera_nota.prg:722-933`) trata os
tipos de movimento vindos do SAP (`cTpMV := aNFCAB[COD_MOV]`) da seguinte forma:
- `"D3"` — devolução: localiza a nota de entrada original via `FR_SAP` (tabela de referência
  cruzada SAP↔GAN) por `ENT_SAI='E'`+filial+documento externo, para vincular a devolução à entrada
  original. `gera_nota.prg:774-788`.
- `"CE"` — idem para o lado de saída (`ENT_SAI='S'`), vinculando à nota de saída original em
  `FRSAID`. `gera_nota.prg:789-805`.
- `"MC"` — rotulado *"Entrada de compras"*.
- `"TC"` — rotulado *"Saida de compras"*.
- `"TM"` / `"CE"` — rotulados *"Transferencia de material consumo"* (não é transferência de
  produto revendável, é consumo interno/material de uso). `gera_nota.prg:889-899`.

Para os itens de "diversas" (`MC`/`TC`/`TM`/`CE`), a função monta os mesmos arrays `AV`/`AV1`...
usados em `lib_supply.prg` (mesmo padrão de "nota diversas" do sistema) e chama a função **local**
`NF_OUTRAS_SAP(...)` (`gera_nota.prg:2148`, não a `NF_OUTRAS` global) para emitir a nota —
sugerindo que existe uma variante específica do motor de emissão de notas adaptada às
particularidades do fluxo SAP (mensagens/validações próprias), mas que **não foi lida em detalhe**
neste levantamento por ser extensa (~1.100 linhas) e não gravar em tabelas de estoque diretamente
(confirmado por grep, seção 8.1). **[INFERÊNCIA]**: `NF_OUTRAS_SAP` provavelmente delega a
gravação real de `EMOVIMTO`/`ESTOQ` para as mesmas rotinas internas compartilhadas que
`NF_OUTRAS` usa (em `ganlib*.prg`, fora do escopo lido) — precisa confirmação.

Fonte: `gera_nota.prg:1-160` (cabeçalho/abertura de tabelas), `722-933` (`imp_nt_sap`),
`1088-1227` (`ent_manual`), `1412-1443` (`ver_item_Egprmat`), grep integral do arquivo por
`estoq|emov|qloc` (sem ocorrências de manipulação real de estoque).

---

## 9. Grupo de produto fiscal (`EGRPMAT`) — impacto em estoque/transferência

Além do achado da seção 8.2 (auto-cadastro via EDI), o grep dirigido a `ganlib3.prg`/
`ganlib3_new.prg`/`ganlib3_old*.prg` (citado no modelo de dados) mostra que `EGRPMAT` é consultado
como **fallback de dados fiscais na montagem do item da nota fiscal (NF-e/NFC-e)** quando o
cadastro principal do produto não tem os dados necessários (`!lEcadMat`), com uma segunda camada
de fallback em `EFHPROD` quando `lEcadMat` está ativo — ou seja, existem **dois cadastros fiscais
alternativos concorrentes** (`EGRPMAT`, mais antigo, e `EFHPROD`, mais novo) usados conforme uma
flag de configuração. Isso já estava documentado no modelo de dados; este levantamento **não
encontrou nenhuma regra em que `EGRPMAT` influencie diretamente uma decisão de estoque ou de
transferência** (por exemplo, não decide se um item pode ser transferido, não afeta cálculo de
SLA, não afeta disponibilidade) — seu único papel identificado é fiscal (compor dados de NCM/
CEST/EAN/descrição na emissão de documentos fiscais que, por sua vez, geram `EMOVIMTO`).
**[INFERÊNCIA]**: não é possível descartar por completo uma influência indireta (ex.: NCM errado
poderia bloquear emissão de nota e, por consequência, bloquear a transferência), mas nenhuma regra
condicional direta foi encontrada nos arquivos lidos neste levantamento.

---

## 10. Restrição de transferência de SKU entre filiais

Foi localizada (mas não lida em profundidade, por estar fora dos arquivos definidos no escopo
desta tarefa) a função `Eh_SkuRestritoTransfFil(cFilOrigem, cFilDestino, cSku, lMensagem)`
(`ganlib6.prg:21348`) — pelo nome e assinatura, testa se um determinado SKU está **restrito** para
transferência entre um par específico de filiais origem/destino, com opção de exibir mensagem ao
usuário. **[INFERÊNCIA]**: provavelmente implementa bloqueios por regime tributário especial,
produto controlado, ou linha de negócio exclusiva de determinada região — **recomenda-se leitura
dedicada desta função antes de reimplementar o fluxo de transferência**, pois representa uma
regra de negócio de bloqueio que pode não estar coberta em nenhum outro ponto deste documento.
Da mesma forma, `ValidaTransfRua(cTipoTransf, cUsuario, cRuaDe, cRuaPara, lMsg, cMsg)`
(`ganlib4.prg:67389`) e `RCustoCriaTransferencias(cFil, nRemito, cSKU, lGrava)`
(`ganlib5.prg:48050` — pelo nome, criação de transferências para fins de "R-Custo", possivelmente
rateio/recalculo de custo) e `simula_entrada_transf(...)` (`ganlib5.prg:45257`) são candidatas
fortes a conter regras de negócio adicionais de transferência não cobertas aqui, mas ficaram fora
do escopo de leitura desta tarefa (arquivos/funções não listados no pedido original).

---

## 11. Supply Chain (`gan_supply.prg`) — o que o arquivo realmente cobre

### 11.1 Achado de escopo

Apesar do nome, `gan_supply.prg` (25.169 linhas) **não implementa transferência física entre
filiais nem grava em `EMOVIMTO`** — uma busca (grep) por `TRANSFEXT`/`TRANSFINT` no arquivo
inteiro não retornou nenhuma ocorrência, e por `emovimto`/`emov->` também não. A única gravação
direta em `ESTOQ` encontrada é a atualização do indicador de ruptura proposital (`ERUPPRO`, seção
11.2). O arquivo implementa, na verdade, o módulo de **planejamento de compras/reposição (Supply
Chain "upstream")**: Open-to-Buy (OTB), geração e alteração de pedidos de compra, agendamento de
recebimento de fornecedores, limites de capacidade de recebimento por CD, e indicadores JIT
Pack/On-Time-In-Full. Isso é relevante para o escopo solicitado ("supply chain e integrações de
estoque") ainda que não seja "transferência entre filiais" propriamente dita.

### 11.2 Ruptura proposital de produto

`fAltera_Ruptura_Estoque()` (`gan_supply.prg:2353-2387`) é a única rotina do arquivo que grava
diretamente em `ESTOQ`: percorre uma tabela temporária (`Tmp_Ruptur`) de produtos marcados como
alterados (`alterado="S"`) e grava `Estoq->eruppro := Tmp_Ruptur->ruptura` — ou seja, `ERUPPRO`
não é um indicador calculado automaticamente a partir de vendas/estoque, é um **flag definido
manualmente pelo time de supply/compras** ("ruptura proposital" = decisão deliberada de deixar o
produto em falta, por exemplo por descontinuação ou troca de linha, não uma ruptura indesejada).
Confirma e detalha o campo `ESTOQ.ERUPPRO` do modelo de dados.

### 11.3 Agendamento de recebimento (capacidade/SLA de recebimento por CD)

Mecanismo análogo — mas distinto — ao SLA de transferência entre filiais: controla a **capacidade
diária de recebimento de mercadoria de fornecedores** em cada CD, por meio das tabelas Oracle
`AG_LIMDATA` (datas com agenda aberta por CD) e `AG_LIMRECEB` (limites por data/tipo de
agenda/área). Telas principais: `EDI_Agenda_Rec()` (`gan_supply.prg:11042`), `Cad_Limite_Rec`
(`gan_supply.prg:15109`), `Tela_Agenda_Rec`/`Tela_Agenda_Ped` (linhas 11296/11982).

Estrutura do limite (`gan_supply.prg:11106-11134`, `15125-15234`):
- **Tipo de limite** (`TPO_LIMITE`): `'AG'` (limite geral da agenda, em quantidade) ou `'AR'`
  (limite por área de armazenagem, em quantidade **e** valor).
- **Área de armazenagem** (`LOC_LIMITE`, só relevante para `'AR'`): três áreas codificadas como
  constantes `AREA_BRANCA`, `AREA_VERMELHA`, `AREA_MARROM` (Branca/Vermelha/Marrom — provável
  classificação por tipo/risco/valor de mercadoria armazenada). `gan_supply.prg:13876-13879`.
- **Tipo de agenda** (`TPO_AGENDA`): `'M'` (Manual — recebimento de pedido de compra manual) ou
  `'J'` (JIT — Just In Time). Legenda exibida ao usuário: *"MAN = Agenda planejada para
  recebimento preferencial de pedidos manuais."* / *"JIT = Agenda planejada para recebimento
  preferencial de pedidos Just In Time."* `gan_supply.prg:15249-15250`.
- **Período** (`PER_LIMITE`): `'M'` (Manhã) ou `'T'` (Tarde) — cada data de agenda tem até 4
  sub-limites (Manhã/Manual, Manhã/JIT, Tarde/Manual, Tarde/JIT). `gan_supply.prg:15181-15234`.

**Validação ao agendar uma entrega** (`Valida_Agendamento`, `gan_supply.prg:13850-14025`):
1. Quantidade pré-agendada não pode ser negativa: `"Quantidade informada invalida"`.
2. Não pode exceder o saldo pendente de agendamento do pedido:
   `"Quantidade informada superior ao que esta pendente de agendamento"`.
3. Não pode exceder o limite de quantidade livre da área de armazenagem do produto
   (`nQtdLivre`, somando `QTD_LIMITE - QTD_UTILIZ` de `AG_LIMRECEB` para a área do produto); se a
   área do produto não estiver cadastrada: `"Favor verificar o cadastro do produto (area de
   armazenagem nao identificada)."`; senão `"Quantidade superior ao limite da area do produto(
   area <área> )."`.
4. Para agendamento **manual** (`cTpoAgenda = "MAN"`), adicionalmente não pode exceder o limite de
   **valor** livre da área: `"Valor superior ao limite da area do produto( <área> )."`. O
   comentário do próprio código esclarece que **o agendamento JIT não tem limite de valor, só o
   manual é limitado por valor** (`gan_supply.prg:13881-13882`: *"Valida somente o limite da area
   manual, a area jit pode inclusive ficar negativo, pois nao ha limite"*).
5. Reconciliação com o **Order Response** do fornecedor (confirmação eletrônica EDI da data/
   quantidade de entrega prevista pelo fornecedor): se a data ou quantidade agendada divergir do
   Order Response, pergunta ao usuário se deseja ajustar o Order Response para refletir o
   agendado, com os textos literais: *"A quantidade informada nao confere com a previsao de
   entrega deste produto.^ Deseja considerar como quantidade de OR a quantidade informada(s/n)
   ?"* e *"A data de agendamento nao confere com a informada pelo fornecedor.^ Deseja considerar
   como data de OR a data da agenda(s/n) ?"* (ou, se não houver nenhum Order Response ainda,
   *"O fornecedor nao informou a previsao de entrega deste produto.^ Deseja considerar como data
   de OR a data da agenda(s/n) ?"*). `gan_supply.prg:13908-14019`.

Também há a mensagem de bloqueio geral quando não existe nenhuma configuração de limite cadastrada
para o período consultado: `"Limite de recebimento nao cadastrado para o periodo"`
(`gan_supply.prg:11148`).

**[INFERÊNCIA]**: este subsistema de agendamento de recebimento (capacidade por CD/área/turno) é
conceitualmente o "SLA de entrada" simétrico ao SLA de saída (`TRANSFEXT`/`TRANSFINT`), mas
opera sobre pedidos de **compra a fornecedor**, não sobre transferências entre filiais — não há
evidência no código lido de que os dois mecanismos (agenda de recebimento x SLA de transferência)
compartilhem tabelas ou lógica.

### 11.4 Geração de pedido de compra

`Procedure GeraPedidoCompra` (`gan_supply.prg:5153`, função extensa, tela full-screen de digitação
manual de pedido) e sua contraparte de alteração `Altera_Pedido_Compra(nEmp, nPed)`
(`gan_supply.prg:23858`) implementam o CRUD completo de pedidos de compra manuais (tabelas
`JCADOC`/`JCOMP`/`JCADOCP`/`JCADFOR`/`JCADFRET`/`JNDEB*`), incluindo geração de numeração
sequencial de pedido (`JSEQ`), cálculo de tributos (ICMS/IPI/ST) por item, e (achado de
governança) uma flag de validação de regra tributária "QIF" (`l_QIF_VALIDAR_OC`) que, quando
ativa, aplica um cenário de regra tributária (`hCenarioRegraTrib`) na composição de cada item.
Este levantamento não leu o corpo completo da função (>1.500 linhas) por estar fora do foco de
"estoque"/"transferência" do escopo solicitado — é majoritariamente lógica de compras/fiscal, não
de movimentação física.

Fonte: `gan_supply.prg:1-25169` (arquivo não lido integralmente — leitura dirigida por
`grep -nE "^(STATIC )?FUNCTION "` e por busca de termos `TRANSFEXT|TRANSFINT|estoq->|emovimto`,
seguida de leitura completa das seções citadas acima: linhas 2353-2390, 5153-5273, 11042-11201,
13850-14025, 15109-15308).

---

## 12. Rotina diária de manutenção/housekeeping (`rot_dir1.prg`)

`rot_dir1.prg` (`FUNCTION main(wparam)`) é um job batch noturno de manutenção de dados, dividido
em ramos por parâmetro (`wparam = '1'`, `'2'`, `'3'`, ou vazio = executa tudo). Não é uma rotina de
negócio de transferência, mas contém regras relevantes ao domínio de estoque:

- **Expurgo de `EMOVIMTO`** (ramo `wparam='3'`): para cada filial em `SPARAMTO`, calcula uma data
  de corte a partir do mês/ano de fechamento (`PFECH_M`/`PFECH_A`) menos 1 ou 2 meses (conforme
  `PF_EST`), e **se a data de corte for anterior a `Date()-90`**, apaga de `EMOVIMTO` todos os
  registros da filial com `MDT < dt` (via `DELETE FROM emovimto WHERE memp=? AND mfil=? AND
  mdt<?` quando Oracle, ou varredura+`dbdelete()` no DBF legado). Confirma a política de retenção
  de histórico de `EMOVIMTO`: **o sistema não mantém indefinidamente o detalhe de movimentação
  por filial** — apenas os últimos ~2-3 meses de fechamento + 90 dias de folga.
  `rot_dir1.prg:413-461`.
- **Correção de `ELIN`/`EPROD` em `ESTOQ`** a partir de `ECADMAT`/`MAT` (produto "verdade"),
  quando o valor em `ESTOQ` diverge do cadastro de produto (`elin<>mlinha .or. eprod<>mprod`).
  `rot_dir1.prg:721-782`.
- **Conferência/expurgo de `EDEVPROD`** (devoluções de produto) contra `EMOVIMTO`: se não existir
  o movimento correspondente em `EMOVIMTO` para a devolução, o registro de `EDEVPROD` é mantido;
  se existir e bater (mesmo tipo/cliente/documento/série), os registros de `EDEVPROD` daquela
  devolução são **apagados** (aparentemente por já terem sido "absorvidos" corretamente pelo
  `EMOVIMTO` e não precisarem mais figurar como pendência). `rot_dir1.prg:787-843`.
- **Correção de saldo de `ELOCAL`/`ESTOQLOC`**: zera `ELOCAL.LCUBIC_US` (cubagem utilizada) para
  todos os registros e depois recalcula somando, para cada linha de `ESTOQLOC` com saldo
  diferente de zero, o volume cúbico do produto (`MAT->MC3`) multiplicado pela quantidade
  (`LQTE_ATU`), respeitando um teto de `9999.9999` — ou seja, a cubagem ocupada de cada
  rua/box é **recalculada do zero todo dia** a partir do saldo físico corrente, não mantida
  incrementalmente. `rot_dir1.prg:1043-1083`.

Demais ramos (limpeza de `TLOJSDO`/`TLOJMOV`/`TLOJFAT` de caixas antigos, estatística de cidades,
duplicidade de `FTABPR`, desativação de OC vencidas, `MARGEMSKU`/`MARGEMPMQ`) são de outros
domínios (caixa/PDV, preços, compras) e não foram detalhados aqui por estarem fora do escopo de
estoque/transferência.

Fonte: `rot_dir1.prg:1-1457` (arquivo lido integralmente).

---

## 13. `ger_ejur.prg` — fora de escopo (confirmado)

Conforme solicitado, foi feita uma investigação rápida e dirigida por grep. `ger_ejur.prg`
(*"base da rotina de dias de juros em estoque gan_89"*, comentário do cabeçalho,
`ger_ejur.prg:1-2`) é uma rotina de **cálculo financeiro de juros sobre o valor do estoque**
(provavelmente para fins de "floor plan"/custo de carregamento de estoque, não de movimentação
física) — o nome sugere ligação com `EST_JUR` (tabela de "estoque jurídico"/"juros em estoque",
não documentada no modelo de dados de estoque atual, fora de escopo). Apenas 2 ocorrências de
`ESTOQ` no arquivo inteiro, ambas dentro de uma sub-rotina de **sumarização/deduplicação de
`ESTOQ`** usada como insumo intermediário do cálculo de juros (cria uma tabela temporária somando
`EQTE_ATU` por produto a partir de `ESTOQ` + um saldo complementar de tabela `TMPTR`, e faz uma
limpeza de duplicidade em `ESTOQ` — deleta linhas duplicadas de mesma empresa/filial/produto e
corrige `ELIN`/`EPROD` a partir de `MAT`, o mesmo padrão de correção visto em `rot_dir1.prg`
seção 12). `ger_ejur.prg:602-688`.

**Conclusão: `ger_ejur.prg` não pertence ao domínio de transferência entre filiais, supply chain
ou integração de estoque — é uma rotina financeira (cálculo de encargo/juros sobre capital
imobilizado em estoque) que apenas lê/deduplicada `ESTOQ` como dado de entrada.** Não foi
documentado em mais detalhe, conforme instrução de escopo.

---

## 14. Síntese de pontos que precisam de validação humana antes de virar código

1. **Lado "entrada" da transferência entre filiais não foi localizado no código lido** (seção 1)
   — `MRP_GeraTransf` só cobre a emissão da nota de **saída** na origem; confirmar em qual rotina
   o recebimento/conferência no destino gera a entrada em `EMOVIMTO`/`ESTOQ`.
2. **Regra de "filial ponte" está sendo desativada rota a rota** via `_SEMPONTEDMND0001699`
   (seção 2) — não codificar como regra fixa; obter o valor atual do parâmetro em produção.
3. **Significado exato de `DiasTransf` vs `DiasEntreg`** em `TRANSFEXTCD`/`TRANSFINTCD` (seção
   3.2) precisa confirmação funcional explícita do time de logística, apesar de o código já
   indicar com boa confiança "prazo de transferência" x "prazo de entrega no destino".
   Nomenclatura física da tabela também precisa correção no modelo de dados: `TRANSFEXTCD`/
   `TRANSFINTCD`, não `TRANSFEXT`/`TRANSFINT`.
   Também há **quatro cópias** da função de edição (`ganlib3.prg`, `ganlib3_new.prg`,
   `ganlib3_old.prg`, `ganlib3_old_090926.prg`) — confirmar qual está ativa em produção.
4. **Algoritmo completo de cálculo de data prevista de entrega envolvendo transferência**
   (função `trata_entrega`, seção 3.4) não foi lido por completo (função muito extensa, parte do
   subsistema "Lei da Entrega") — necessário antes de reimplementar o cálculo fim-a-fim de prazo.
5. **Regra de "primeiro box com saldo suficiente" em `Qtdade_Estoque_Filial`** (seção 4) não
   fraciona quantidade entre boxes — confirmar se é o comportamento desejado.
6. **Funções candidatas a conter regras de negócio adicionais de transferência não lidas** neste
   levantamento (fora do escopo de arquivos definido pela tarefa): `Eh_SkuRestritoTransfFil`
   (`ganlib6.prg:21348`), `ValidaTransfRua` (`ganlib4.prg:67389`), `RCustoCriaTransferencias`
   (`ganlib5.prg:48050`), `simula_entrada_transf` (`ganlib5.prg:45257`), `ret_transp`
   (`ganlib1.prg:70116`), `NF_OUTRAS`/`NF_OUTRAS_SAP` (motor central de emissão de notas, não
   lido — é onde a gravação real de `EMOVIMTO`/`ESTOQ` provavelmente acontece).
7. **Encadeamento EDI→conferência→EMOVIMTO** (seção 8.1) — confirmar a existência e o
   funcionamento da etapa de conferência que transforma `EREMAT_CP` em `ERECOMP`, e ler
   `cor_nf_emovimto.prg` (já citado no modelo de dados, não lido neste levantamento) para fechar
   o ciclo completo de entrada de mercadoria via EDI.
8. **Códigos de movimento `IX`/`IY`** (seção 6) parecem ser específicos de uma campanha pontual de
   2015 — confirmar em `ECADMOV` de produção se ainda existem/são usados antes de reaproveitar o
   padrão.
9. **Frequência de uso das ferramentas manuais de correção de `EMOVIMTO`** (seção 7) sugere falha
   recorrente do processo automático — vale investigar a causa raiz antes de portar a correção
   manual como "normal".
10. **Vulnerabilidade a estornos duplicados mitigada apenas por `NOT EXISTS`** na função de
    cancelamento manual de `EMOVIMTO` (seção 7.1) — revisar se essa é proteção suficiente contra
    concorrência (dois usuários cancelando ao mesmo tempo) no novo sistema.
