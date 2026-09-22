# Fase 2 — Regras de Negócio: Lista de Casamento — Fila de Status de AF para o Site (LSTSTATUS) e Serviços Vendidos Vinculados (FRSERV/GTAB="LC")

> Sub-tema da Fase 2 (regras de negócio), último dos 12 domínios do levantamento. Cobre exclusivamente
> a fila outbox `LSTSTATUS` (eventos de status de Autorização de Faturamento — AF — enviados ao site de
> e-commerce) e o vínculo de Serviços Vendidos (`FRSERV`) a uma Lista de Casamento via `GTAB="LC"`. O
> ciclo de vida central da Lista de Casamento (`LSTCASAM`/`LSTCOBS` — cadastro, itens, cartão de
> felicitação, devolução/crédito) é documentado em paralelo por outro levantamento e **não é repetido
> aqui**, exceto no mínimo necessário para explicar o que dispara a gravação de um registro em
> `LSTSTATUS`.
>
> Rotinas lidas: `ganlib3.prg` (funções `GravaStatusAF`, `EfetivarAF`, `GeraXML`, `sGeraXML`/
> `SendWebService`, `DefineHostWS`, `GeraProcPend`, `ConvTipoLC` — lidas por trecho, arquivo tem ~90 mil
> linhas); `internet.prg` (funções `CapturaAF`, `GeraStatusAF` — lidas por inteiro dentro do trecho
> relevante); `extrai_garantias.prg` (lido quase por inteiro, os dois blocos `GTAB=="LC"`); `caixa_lib.prg`
> (função `Cancela_PosPago` lida por inteiro; trechos de venda/troco de serviço em LC lidos por grep
> direcionado, arquivo tem dezenas de milhares de linhas); `loja.prg`, `trocas.prg`, `rot_dir.prg`,
> `ganlib6.prg`, `gan_1.prg`, `ganlib2.prg`, `monitorlc.prg` (lidos por grep direcionado nos pontos de
> chamada de `GravaStatusAF`/`pend_gan`).
>
> Convenção: toda regra cita `arquivo.prg:linha` ou o nome da função; tudo que for deduzido sem
> confirmação explícita no código está marcado **[INFERÊNCIA]**. Mensagens de erro/alerta são citadas
> literalmente. Note-se que o repositório contém cópias `*_old.prg`/`*_new.prg`/`*.bak` dos arquivos
> centrais (`ganlib3_old.prg`, `ganlib3_new.prg`, `ganlib3_old_090926.prg`, `ganlib3.prg.bak`); todas as
> citações abaixo referem-se ao arquivo "vivo" sem sufixo (ex.: `ganlib3.prg`), que é idêntico aos `_new`
> e diverge apenas ligeiramente dos `_old*` — as cópias não foram analisadas por não serem o fonte ativo.

---

## 1. Visão geral do fluxo — dois sentidos, duas filas diferentes, nenhuma delas com retry real

A integração de Autorização de Faturamento (AF) da Lista de Casamento com o site de e-commerce é
**bidirecional**, e cada sentido usa uma tabela/fila diferente:

- **GAN → Site** (avisar o site de uma mudança de status de AF): fila `LSTSTATUS`, alimentada por
  `GravaStatusAF()` (`ganlib3.prg:1115-1165`) e drenada por `GeraStatusAF()` (`internet.prg:5602-5662`),
  que efetivamente envia via `GeraXML(nTIPO_AUTORIZACAO_FATURAMENTO, ...)`.
- **Site → GAN** (o site solicita a geração/cancelamento de uma AF, tipicamente por confirmação dos
  noivos ou por ação de televendas): tabelas do próprio Oracle do site, expostas por dblink/schema
  `fastservice.wslc_af_cabecalho` / `fastservice.wslc_af_itens`, lidas por `CapturaAF()`
  (`internet.prg:5249-5576`), que aciona `EfetivarAF()` (`ganlib3.prg:547-1078`) — a mesma função usada
  quando a AF é gerada localmente pelo GAN.

**Achado central deste levantamento**: nenhum dos dois sentidos tem retry efetivo em caso de falha de
rede/timeout/resposta inesperada do web service. Ver §2.4 e §2.5 para a evidência detalhada — em
resumo, `LSTSTATUS.ENVIADO` é marcado `"S"` **independentemente do sucesso do envio**, e o mecanismo
genérico de pendência (`pend_gan`) que existe para os demais tipos de XML da Lista de Casamento é
**explicitamente excluído** para o tipo `AUTO_FAT` (o tipo de XML gerado a partir de `LSTSTATUS`) por
uma rotina de manutenção (`monitorlc.prg`) que apenas descarta essas pendências em vez de reprocessá-las.

---

## 2. LSTSTATUS — fila GAN → Site

### 2.1. Quando um registro é criado — `GravaStatusAF()`

`GravaStatusAF(nStatus, nAfSite, nNumOrigAf, nRecnoLstCasam)` (`ganlib3.prg:1115-1165`) é a única rotina
que grava em `LSTSTATUS`. Ela **não é chamada apenas na criação inicial da AF** — é chamada a cada
mudança de status relevante do ciclo de vida da AF/remessa associada ao item da lista, com o código de
status como primeiro parâmetro:

| Código | Significado (comentário no código) | Onde é disparado |
|---|---|---|
| `"1"` | AF confirmada | `EfetivarAF()`, ao gravar `NAF`/`NGER_AF` com sucesso — `ganlib3.prg:1060` |
| `"2"` | NF RM (remessa) emitida | `rot_dir.prg:54` (rotina diária, ver §2.2); `ganlib6.prg` (dispatch/romaneio, ver §2.2); `ganlib2.prg:57526,57737` (emissão via R5/RM/N3/VV) |
| `"3"` | NF RM despachada | `ganlib6.prg:14911,14924,15267,15291,15671,16322,16335,16654,16678,16979` (rotina de geração de romaneio de saída, ver §2.2) |
| `"4"` | NF RM entregue | `gan_1.prg:51438,51450,51575,51587,51603,51710,51722,51738` |
| `"5"` | AF cancelada por indisponibilidade de entrega/instalação (`VincularEntregaInstala` falhou) | `ganlib3.prg:755` |
| `"6"` | AF cancelada por falta de pack (produto bloqueado/fora de linha/sem dias de pack) — **só quando a origem é o Site** (ver §2.3) | `ganlib3.prg:834,850,858,893,909,917,981,998,1007` |
| `"8"` | Devolução de remessa (nota tipo D5/RR/N4) associada à AF | `trocas.prg:9063` |
| `"9"` | Nota fiscal VF/MF devolvida | `ganlib3.prg` (verificação `!Empty(lstcasam->nnfdv)`, via `internet.prg:5451`); `trocas.prg:9031` (devolução de VF/DF/R2) |
| `"11"` | AF cancelada pelos noivos no site | `ganlib3.prg:600` (`EfetivarAF`, quando `cOrigem="E"` e `lSoCancelar` ou já existe `NAF`) |

Fonte da tabela de status: grep completo de `GravaStatusAF(` em todo o repositório (ver comentários
inline citados na coluna 2), cruzado com o corpo de `EfetivarAF()` (`ganlib3.prg:547-1078`) para os
códigos `1`, `5`, `6`, `11`.

`GravaStatusAF()` copia o **estado atual de `LSTCASAM`** (produto, sequência, preço, pedido,
presenteador via `SCADGER->RNOM`, nota fiscal, filial, série, data, AF, data de entrega, origem) para um
novo registro em `LSTSTATUS`, junto com `nStatus`, a data/hora corrente e `ENVIADO := " "` (pendente).
Fonte: `ganlib3.prg:1138-1160`.

**Contrato implícito e não defendido**: o comentário da função diz literalmente `"OBS. o LstCasam deve
estar posicionado"` (`ganlib3.prg:1113`). Quando `nRecnoLstCasam` não é informado (a maioria das
chamadas — todas exceto `ganlib2.prg:57526,57737`), a função **não valida** que o alias `lstcasam` está
de fato posicionado no registro correto (nem sequer que não está em `EOF()`); ela simplesmente lê
`lstcasam->ncodlst`, `lstcasam->ncod` etc. do que estiver posicionado no momento da chamada. Cada
chamador é responsável por deixar `lstcasam` no registro certo antes de chamar — confirmado em
`rot_dir.prg:39-54`, onde `lstcasam` é o alias corrente de um loop `do while !eof()` sobre uma query
Oracle de `LSTCASAM`, e a chamada a `GravaStatusAF("2")` ocorre dentro desse loop sem reposicionamento
explícito. **Anti-padrão**: nenhuma validação defensiva dentro da função; um bug de posicionamento em
qualquer chamador (presente ou futuro) geraria um registro de `LSTSTATUS` com dados de um item de lista
errado, silenciosamente.

### 2.2. Origem "S" vs. "E" — correção a uma premissa do levantamento de dados (Fase 1)

O levantamento de dados (`docs-claude/data-model/12-lista-casamento-e-residuais.md:220`) documentou o
campo `LSTSTATUS.ORIGEM` como `"S"=Site, "G"=Gerado/manual`. A leitura do código de negócio mostra que
**o valor efetivamente usado para "veio do site" é `"E"`, não `"S"`**:

- `EfetivarAF(cOrigem, ...)` usa `Default cOrigem to "G"` (`ganlib3.prg:571`) e testa
  `If cOrigem = "E" .and. (...)` para o ramo de cancelamento pelos noivos (`ganlib3.prg:599`) e
  `fcarped->CCODTABOR == "92"` combinado a `EhPresenteador()` para distinguir pedido de convidado vs.
  noivos (`ganlib3.prg:750`).
- `CapturaAF()` (o ponto de entrada do fluxo Site→GAN, ver §3) lê `cOrigem := CAB->aforigin` diretamente
  da tabela do site `fastservice.wslc_af_cabecalho` (`internet.prg:5341`) e repassa esse valor,
  sem tradução, para `EfetivarAF()`.
- `LSTSTATUS.ORIGEM` é gravado como `lstcasam->norigem` tal como veio (`ganlib3.prg:1157`), e
  `lstcasam->norigem` é gravado com o próprio `cOrigem` recebido por `EfetivarAF`
  (`ganlib3.prg:1057`).

Ou seja, **[INFERÊNCIA]** (não foi possível inspecionar o código-fonte do site, que roda fora deste
repositório): o valor literal que a tabela `wslc_af_cabecalho.aforigin` contém quando a AF vem do site é
muito provavelmente `"E"`, não `"S"`. Nenhuma comparação a `"S"` foi encontrada em nenhum arquivo do
repositório. Recomenda-se, antes da reescrita, confirmar com uma amostra real de dados de produção
(`SELECT DISTINCT aforigin FROM fastservice.wslc_af_cabecalho` e/ou `SELECT DISTINCT origem FROM
lststatus`) qual é o valor real, já que o documento de dados desta mesma base declarou `"S"` sem citação
de código de negócio.

### 2.3. Regra assimétrica: falta de pack só cancela a AF quando a origem é o site

Dentro de `EfetivarAF()`, toda vez que um item não tem "pack" disponível (produto embalado/pronto para
expedição) e a data de entrega não pode ser cumprida, o comportamento diverge conforme `cOrigem`
(`ganlib3.prg:826-918`, repetido em quatro pontos estruturalmente idênticos do mesmo laço de validação
de itens do pedido):

- **`cOrigem = "G"`** (AF gerada manualmente por operador do GAN): exibe um alerta em tela
  (`myalert("Aviso: Cod. "+fcarp_cp->dcod+" esta' " + ... + ". ^Nao e' permitida a autorizacao da
  entrega.","Atencao")` ou `msg("Produto Bloqueado, somente autorizacao da entrega com
  Estoque...")`) e **não grava `LSTSTATUS`** — o operador vê o erro na hora e pode agir.
- **`cOrigem <> "G"`** (isto é, veio do site/`"E"`): **não mostra nada em tela** (processo batch sem
  usuário interativo) e grava `GravaStatusAF("6", nNumAf)` para que o site seja notificado
  assincronamente do cancelamento.

Em ambos os casos `lTemProblema := .t.` e a AF não é efetivada; a diferença é puramente sobre *como o
erro é comunicado* (tela vs. fila assíncrona) — consistente com o fato de que uma chamada vinda do site
não tem operador humano observando a tela do GAN no momento.

### 2.4. Envio ao site — `GeraStatusAF()` marca "enviado" mesmo quando o envio falha

`GeraStatusAF(nLinha, cPathDest)` (`internet.prg:5602-5662`) é a rotina que efetivamente drena a fila.
Tem dois ramos (Oracle e DBF legado — mesma lógica, sintaxe diferente):

```
' internet.prg:5613-5619 (ramo Oracle)
aRet := Query("select codlista,sequencia,sr_recno from lststatus where enviado is null order by enviado",...)
for each nCont in aRet
   lststatus->(dbgoto(nCont[3]))
   GeraXML( nTIPO_AUTORIZACAO_FATURAMENTO, nCont[1], nCont[2], , , , , , , .T. )
   Query("update lststatus set enviado=? where sr_recno=?",{"S",nCont[3]},.t.,,,2)
   oSQL2:commit()
next
```

**O retorno de `GeraXML()` não é capturado nem verificado.** `GeraXML()` retorna `lRet`, que reflete se
o web service respondeu com a tag esperada dentro do timeout (ver §2.5) — mas esse valor é
descartado aqui. O `UPDATE ... SET enviado='S'` roda **incondicionalmente** logo em seguida, sucesso ou
falha de rede/timeout/resposta inválida. O ramo DBF legado (`internet.prg:5624-5648`) tem exatamente o
mesmo problema — grava `lststatus->Enviado := "S"` sem checar o retorno de `GeraXML`.

**Consequência de negócio**: um registro de `LSTSTATUS` que falhou ao ser enviado (queda de rede,
timeout de 120s, web service fora do ar) é marcado como enviado com sucesso e **nunca mais será
reprocessado por esta rotina**, pois o próximo `select ... where enviado is null` não o encontrará mais.

### 2.5. O que acontece quando o envio realmente falha — existe retry, mas não para este tipo de XML

`GeraXML()` delega o envio HTTP/SOAP a `sGeraXML()`/`SendWebService()` (`ganlib3.prg:47104-47472`), que:

1. Monta o envelope SOAP manualmente e envia por socket cru (`INetConnect`, `INetSendAll`,
   `InetDataReady`/`InetRecv` com timeout de 120000ms — `ganlib3.prg:47311-47429`).
2. Define `lReturn := At(cAnswer, cResposta) > 0` — verdadeiro somente se a resposta HTTP contiver a tag
   esperada (`"<InsertBillingAutorizationStatusResult>"` para o tipo AF — `ganlib3.prg:47997`)
   (`ganlib3.prg:47452`).
3. Se a conexão falhar (`nErrorCode <> 0`), mostra `Alert("Erro de conexao.^Por favor tente novamente
   dentro de alguns instantes.")` (`ganlib3.prg:47445`) — mensagem dirigida a um usuário interativo, sem
   sentido num processo batch/cron sem tela.
4. **Se `!lReturn` (falha) ou `!lEnviaXML`**, chama `GeraProcPend(nTipo, nCodLst, nSeqGeral, lServico)`
   (`ganlib3.prg:47466-47470`), que grava uma pendência na tabela genérica `pend_gan`
   (`tipo`, `codigo`, `seqgeral`, `status='P'`, `obs='Pendencia de processamento'`) — **esta é a fila de
   retry real da integração Lista de Casamento↔Site**, mas é **separada de `LSTSTATUS`** e cobre todos
   os tipos de XML da LC (cabeçalho, itens, cartão, crédito, devolução, autorização de faturamento),
   convertidos para uma sigla curta por `ConvTipoLC()` (`ganlib3.prg:47543-47588`) — o tipo
   `nTIPO_AUTORIZACAO_FATURAMENTO` vira a sigla `"AUTO_FAT"` (`ganlib3.prg:47571`).

**Porém, o tipo `"AUTO_FAT"` é explicitamente descartado, não reprocessado**, por uma rotina de
manutenção em `monitorlc.prg`:

```
' monitorlc.prg:1427-1432
// Tipo CARTAO DE FELICITACAO e AUTO_FAT nao eh mais utlizado.
aDeleta := {}
cSql := "DELETE FROM pend_gan WHERE (tipo=?"; AAdd( aDeleta, "CARTAO_FEL" )
cSql += " OR tipo=?)"; AAdd( aDeleta, "AUTO_FAT" )
cSql += " AND STATUS=?"; AAdd( aDeleta, "P" )
```

Isto ocorre **antes** de `monitorlc.prg` processar o restante das pendências de `pend_gan` com status
`"P"` (a query de reprocessamento real está em `monitorlc.prg:1436-1438`, que explicitamente exclui os
tipos já deletados). Ou seja: mesmo a única rede de segurança genérica que existiria para uma falha de
envio de status de AF é **desativada de propósito** para esse tipo específico de XML — o comentário
confirma que isso é intencional ("não é mais utilizado"), mas o efeito colateral é que **não existe
nenhum retry funcional para uma falha de envio de `LSTSTATUS`**: o registro já foi marcado `ENVIADO='S'`
em `LSTSTATUS` (§2.4) e sua eventual cópia em `pend_gan` é apagada sem reenvio.

### 2.6. Expurgo de 30 dias — apaga pendentes e enviados indiscriminadamente

Ambos os ramos de `GeraStatusAF()` expurgam registros de `LSTSTATUS` com mais de 30 dias,
**sem checar `ENVIADO`**:

- Oracle: `Query("delete from lststatus where data <= ?",{Date()-30},...)` (`internet.prg:5622`).
- DBF legado: laço por `DbSetOrder(2)` (índice por `DATA`) que deleta todo registro com
  `data <= (Date()-30)`, **independente do valor de `enviado`** (`internet.prg:5652-5660`).

Combinado com §2.4 (registro marcado `"S"` mesmo quando o envio falhou) e §2.5 (retry desativado para
este tipo), o resultado prático é: **um evento de status de AF que falhou ao ser comunicado ao site é
perdido silenciosamente em até 30 dias**, sem log de erro dedicado, sem alerta, sem reprocessamento —
confirmando a hipótese levantada no escopo desta tarefa.

### 2.7. Payload XML enviado ao site

Quando o envio ocorre, os campos de `LSTSTATUS` são mapeados 1:1 para tags XML dentro do elemento
`<AUTORIZACAO_FATURAMENTO>` (parâmetro SOAP `xmlBillingAutorizationStatus`, método
`InsertBillingAutorizationStatus`, endpoint `/WeddingServiceHost/WeddingServiceHost.svc`, porta 80,
host hardcoded `10.150.154.101` em produção ou `cIPSite` em homologação — `ganlib3.prg:46744-46769`,
`ganlib3.prg:47995-47999`, `ganlib3.prg:48052-48080`):

`CODIGO_LISTA_SITE`, `CODIGO_PRODUTO_SITE`, `SEQUENCIA`, `STATUS` (o código de §2.1),
`DESCRICAO_PRODUTO`, `VALOR_UNITARIO`, `CODIGO_PEDIDO_GAN`, `PRESENTEADOR`, `CODIGO_NFVF`, `FILIAL`,
`SERIE`, `NFVF_DATA`, `CODIGO_AF`, `ORIGEM_AF`, `DATA_AUTORIZACAO`, `HORA_AUTORIZACAO`, `DATA_ENTREGA`,
`PERIODO` (sempre vazio — `Aadd( aField, { "PERIODO", "" } )`, `ganlib3.prg:46763`, nunca preenchido em
nenhuma chamada encontrada — **[INFERÊNCIA]** campo morto/vestigial no contrato XML).

Host, porta e credenciais estão **hardcoded no fonte** (não em tabela de parâmetros/régua), inclusive
IPs de produção antigos comentados como histórico (`ganlib3.prg:48054-48057`) — ponto a revisar na
reescrita (externalizar configuração de endpoint).

---

## 3. Fluxo inverso — Site → GAN (`CapturaAF`)

`CapturaAF(nLinha, cPathDest)` (`internet.prg:5249-5576`) é o processo (presumivelmente rodado por
agendador — **[INFERÊNCIA]**, não há evidência de cron dentro deste arquivo, mas o padrão dos demais
processos de `internet.prg` como `Faturar`, `Precos`, `StatusPedido` é rodar via `Main()` chamado
externamente por agendamento) que lê o outbox do **próprio site**:

1. Query em `fastservice.wslc_af_cabecalho WHERE processadogan = 'P'` (`internet.prg:5306-5317`) —
   cabeçalho de cada solicitação de AF pendente, com origem (`aforigin`), número de AF do site
   (`idweddingaf`), vendedor (`idseller`), datas e endereço de entrega completo.
2. Para cada cabeçalho, query em `fastservice.wslc_af_itens WHERE idcabecalhofk = ?`
   (`internet.prg:5373-5380`) — os itens (SKU, sequência, NF de venda, filial, status do item).
3. Localiza o registro correspondente em `LSTCASAM` por `NCODSITE + NCOD + NSEQ`
   (`internet.prg:5396,5429`) — note que a busca usa `NCODSITE` (código da lista no site), não
   `NCODLST` (código no GAN), confirmando que o vínculo é sempre pelo identificador do lado que iniciou
   a operação.
4. Valida, nessa ordem, três condições de bloqueio antes de chamar `EfetivarAF`:
   - Se `!Empty(lstcasam->nnfdv)` (nota já devolvida): grava `GravaStatusAF("9")` e loga erro
     (`internet.prg:5450-5452`).
   - Senão, se `!Empty(lstcasam->nnfrem)` **e** a remessa não está cancelada/já foi entregue: grava
     `GravaStatusAF("2")` (repete o aviso de "remessa já emitida", sem nova ação) (`internet.prg:5454-5460`).
   - Senão, verifica estoque via `Verifica_estoque_AF(...)` (não lida em profundidade — fora do escopo
     desta tarefa, é uma função grande de resolução de disponibilidade cross-CD). Se falhar, marca
     `cStatusItem := "11"` **antes** de chamar `EfetivarAF`, o que faz `EfetivarAF` ser chamada com
     `cOrigem := "E"` (força o cancelamento da AF pelo próprio `EfetivarAF`, ramo do §2.1/status `"11"`)
     em vez do `cOrigem` original recebido do site (`internet.prg:5487,5504`).
5. Chama `EfetivarAF(...)` com todos os dados de endereço lidos do payload do site
   (`internet.prg:5504-5527`) — é o mesmo ponto de entrada usado internamente pelo GAN, então toda a
   lógica de pack/estoque/entrega do §2.1-2.3 se aplica igualmente a AFs originadas do site.
6. Ao final de cada cabeçalho processado, marca `UPDATE fastservice.wslc_af_cabecalho SET
   processadogan = 'C' WHERE idcabecalho = ? AND code = ? AND processadoGAN = 'P'`
   (`internet.prg:5554-5557`) — **commitado imediatamente após**, independentemente de o item ter
   gerado erro (`cErros`) ou sucesso; a variável `lErros`/`cErros` só controla o disparo de um e-mail de
   alerta (`internet.prg:5545-5553`) para `mathetl@br.ibm.com`/`rafmor@br.ibm.com` — **[INFERÊNCIA]**
   endereços de e-mail de fornecedor terceirizado (IBM), hardcoded no fonte; provável equipe de suporte
   de outsourcing da integração à época do desenvolvimento (comentários "Expansao LC" datam de 2012-2013).

Cada cabeçalho é processado dentro de uma transação `BeginTransaction(2)/EndTransaction(2)` própria por
item de remessa (não por cabeçalho inteiro), e o `processadogan='C'` do cabeçalho é marcado fora dessa
transação, num `Query(...)` isolado com `oSql3:Commit()` (`internet.prg:5556-5557`) — **[INFERÊNCIA]**
uma falha após o processamento de alguns itens mas antes desse commit final deixaria o cabeçalho
reprocessável na próxima execução (o que é o comportamento correto de outbox), mas uma falha depois
do commit e antes do fim do loop de itens seguintes não foi testada neste levantamento.

---

## 4. FRSERV com GTAB="LC" — Serviço Vendido vinculado a um item da Lista de Casamento

### 4.1. Como o vínculo é criado na venda (PDV)

A venda de um serviço (garantia estendida, seguro, POSA/suporte digital) dentro de um pedido cuja
tabela de negócio é `"LC"` recebe o vínculo automaticamente — **não há uma tela específica em que o
vendedor "escolha" a qual item da lista associar o serviço**; o vínculo é herdado do próprio pedido:

- Em `loja.prg:12305-12307`, ao montar o registro temporário do serviço (`frserv_tmp`), o sistema só
  gera um `CODLCSEQ` novo (`nCodSeqGeral := pegaid("CODLCSEQ")`) **se `cTbl=="LC"`** — ou seja, a
  variável de tabela do pedido corrente (`cTbl`) já é `"LC"` antes da venda do serviço, porque o pedido
  em si é um pedido de Lista de Casamento.
- `frserv_tmp->gcodlst := nCodLst` e `frserv_tmp->gseqgeral := nCodSeqGeral` são gravados junto com os
  demais campos do serviço (`loja.prg:12357-12358`).
- Após a gravação, se `frserv_tmp->gtab=="LC" .and. cz == "CL"` (código de condição de pagamento `"CL"`
  — **[INFERÊNCIA]** provável "Crediário Lista"/condição específica de pagamento vinculado a crédito da
  lista, não confirmado por nome completo no código), chama
  `GC_GerarReservaServ(nCodLst, .T., frserv_tmp->gvrserv)` (`loja.prg:12398-12399`) — reserva de crédito
  vinculada à lista para o valor do serviço, dentro do módulo de Gestão de Crédito (não detalhado neste
  levantamento — fora do escopo).

Esse mesmo padrão (`gcodlst`/`gseqgeral` setados condicionalmente a `GTAB=="LC"`) se repete em
`export2site.prg:145,232` e `reenv_credlc.prg:74,95` — rotinas de reenvio/retificação que tratam
`gcodlst` como um campo já preenchido a ser corrigido, não como a gravação original.

### 4.2. Sincronização do serviço com o site após alteração de nota (RFS13970 "Troco de LC")

Quando um serviço vinculado a `GTAB=="LC"` tem sua nota fiscal de origem trocada (rotina de
refaturamento/transferência de serviço para nova nota, `caixa_lib.prg:13168-13246`, código identificado
pela tag `RFS13970 - Troco de LC`), o sistema:

1. Transfere o vínculo do serviço (`VinculaServicoNovaNota()`) e atualiza `GNF`/`GPED`/`GFIL`/`GSERIE`
   do `FRSERV` para a nova nota (`caixa_lib.prg:13176-13179`).
2. Se o serviço ainda não tinha `gseqgeral` (`frserv->gseqgeral==0`), gera um novo
   (`pegaid("CODLCSEQ")`) — cobre o caso de serviços antigos criados antes dessa numeração existir
   (`caixa_lib.prg:13181-13184`).
3. Reenvia o item ao site via `GeraXML(2, frserv->gcodlst, frserv->gseqgeral, ..., lServico := .T.)`
   (`caixa_lib.prg:13189`) — tipo `2` é "Inclusão/Alteração de Itens da Lista de Casamento"
   (§ comentário em `ganlib3.prg:45773`), e o parâmetro `lServico=.T.` faz `ConvTipoLC` classificar essa
   pendência como `"INC_SERV"` em vez de `"INC_ITENS"` caso o envio falhe (`ganlib3.prg:47557-47559`) —
   **diferente do XML de status de AF (`AUTO_FAT`, §2.5), este tipo de pendência não é excluído por
   `monitorlc.prg`, logo tem retry funcional real** via `pend_gan`.

Esse bloco existe **duplicado literalmente** dentro do mesmo arquivo (`caixa_lib.prg:13168-13190` e
`caixa_lib.prg:13216-13238`) — a única diferença é a origem do serviço a transferir (via `frscomp`
migrado para Oracle vs. código legado DBF, conforme comentário `RFS36907 SP25 - Codigo antigo` na linha
13197). Consistente com o padrão de duplicação Oracle/DBF observado em outros módulos já documentados
neste projeto.

### 4.3. `extrai_garantias.prg` — resolução de filial/nota quando o produto foi entregue por outra filial

`extrai_garantias.prg` é um **relatório/extração batch manual** (não um processo agendado): tela
interativa "EXTRACAO DE GARANTIAS/SEGUROS - REPASSE" (`extrai_garantias.prg:38`) em que um operador
escolhe o tipo (`Garantia`/`Seguro`/`Seguro+Quebra`/`Quebra Acidental`/`Apple Care`) e um período de
venda, e o sistema gera um CSV (`extrai_<tipo>_<data>_<hora>.csv`) enviado por e-mail
(`extrai_garantias.prg:33-58`) — usado para conciliação de repasse financeiro à seguradora/fornecedor
do serviço, **não é parte da integração em tempo real com o site**.

O bloco de resolução de filial/nota fiscal (duplicado em dois pontos estruturalmente idênticos —
`extrai_garantias.prg:310-354` usando o hash `hRegfrserv` da versão Oracle, e
`extrai_garantias.prg:806-850` usando o alias DBF `frserv` da versão legada) só entra em ação quando:

```
if cTipoNF $ "VF MF"                                   // nota de venda ainda no formato antigo VF/MF
   if hRegfrserv:gdtvengar < ctod(regua("_dtnfe"))      // vencimento da garantia é anterior ao corte de NF-e
      if hRegfrserv:gtab=="LC"                          // serviço vinculado a uma Lista de Casamento
```

Ou seja, a lógica especial de filial só se aplica a garantias/seguros **antigos** (vendidos antes do
parâmetro de corte `regua("_dtnfe")` — provável data de virada para NF-e — **[INFERÊNCIA]**, o nome da
régua sugere isso mas seu valor não foi consultado neste levantamento) cuja nota ainda está no regime
`VF`/`MF`. Dentro dessa condição, para `GTAB=="LC"`:

1. Busca em `LSTCASAM` por `NNOIVA == GCLI` (índice 2) e depois filtra por `NPED == GPED`
   (`extrai_garantias.prg:321-324,817-820`) — ou seja, o vínculo entre o `FRSERV` e o item específico da
   lista é feito pelo **cliente comprador (noiva) + pedido**, não por um campo direto de item; a rotina
   não distingue *qual item* da lista gerou a garantia, apenas o pedido como um todo.
2. **Se `lstcasam->nnfrem==0`** (nenhuma nota de remessa foi emitida para esse item — produto ainda
   saiu direto pela nota de venda original): usa `cFilial := lstcasam->nfilnfvf` (filial que emitiu a
   nota de venda/faturamento).
3. **Se `lstcasam->nnfrem<>0`** (existe uma nota de remessa — o produto foi despachado por uma nota
   separada, tipicamente de um CD/filial diferente da filial de venda, análoga ao padrão R4/R5/RM
   observado em outros módulos): usa `cFilial := lstcasam->nfil` (a filial que efetivamente despachou o
   produto), força `cTipoNF := "RM"` e usa `NNFREM`/`NSERIE_REM` como número/série da nota — isto é, a
   extração passa a reportar a nota de **remessa/despacho físico**, não a nota de venda original, e
   marca `lVerificaDV := .T.` para que o restante da rotina também verifique se essa remessa teve
   devolução (`NNFD5`/devolução associada — não detalhado, fora do foco desta tarefa).

Isso confirma diretamente a pergunta-guia da tarefa: como o produto de uma Lista de Casamento pode ter
sido vendido em uma filial mas fisicamente despachado de outra (centro de distribuição/filial de
CD, via nota de remessa "RM"), o relatório de repasse de garantia precisa saber qual filial realmente
expediu o produto (para fins de rateio/custo de repasse) — e a única forma de descobrir isso é
consultando `LSTCASAM.NNFREM`, já que `FRSERV` por si só só sabe a nota/filial de **venda** do serviço
(`GNF`/`GFIL`), não a de expedição do produto físico ao qual o serviço está associado.

### 4.4. Cancelamento de serviço (`GSTATUS="C"`) — sem regra especial para GTAB="LC"

A rotina de cancelamento de serviço no PDV, `Cancela_PosPago(lProcRotinas)`
(`caixa_lib.prg:30539-30604`), é **genérica** e **não verifica `GTAB` em nenhum momento**:

1. Tela pede Empresa/Filial/Pedido; busca `FRSERV` pelo índice 7
   (`GEMP+GFIL+"H"+PADL(GPED,7)` — `caixa_lib.prg:30558,30575`).
2. Único gate de negócio: `If Empty(frserv->GDTTCANC)` — impede cancelar um serviço já cancelado,
   respondendo `"Documento ja cancelado em: "+ dtoc(frserv->GDTTCANC)` (`caixa_lib.prg:30592-30594`).
3. Se ainda não cancelado: grava `GSTATUS := "C"`, `GDTTCANC := Date()`, `GDTCANCCX := Date()`,
   `GUSUARCAN := SEN_NOME` (usuário logado) (`caixa_lib.prg:30578-30588`).
4. **Regra que não depende de `GTAB`, mas de `GSERV`**: se o tipo do serviço é seguro/RF/quebra
   (`GSERV $ "S" .or. "Q" .or. "V"`), limpa `GENVSTATUS := ""` — flag de status de envio à
   seguradora (RSA), forçando que o cancelamento seja (re)enviado à integração de seguros na próxima
   rotina de sincronização (comentário `IN13388245 - Limpando a Flag para que seja enviado o
   Cancelamento para RSA` — `caixa_lib.prg:30582-30585`).

**Conclusão desta pergunta-guia**: não existe, nesta rotina, nenhuma verificação de `GTAB=="LC"` nem
qualquer efeito colateral sobre `LSTCASAM`/`LSTSTATUS`/o site quando um serviço vinculado a uma lista é
cancelado no PDV — o cancelamento de um serviço `GTAB="LC"` segue **exatamente** o mesmo caminho de
código que o cancelamento de qualquer outro serviço avulso. **[INFERÊNCIA]** isso pode ser intencional
(o site não precisa saber do cancelamento de uma garantia, só dos produtos/AF da lista em si) ou pode
ser uma lacuna não intencional (se o negócio esperasse que o site fosse notificado do cancelamento de um
serviço vinculado à lista, essa notificação não existe neste caminho de código). Não foi encontrada
nenhuma outra rotina de cancelamento de `FRSERV` que trate `GTAB=="LC"` de forma diferenciada — apenas
os pontos de **venda**/**troco de nota** (§4.1-4.2) tratam `GTAB=="LC"` de forma especial; cancelamento,
não.

---

## 5. Anti-padrões, bugs e código morto observados neste domínio

1. **Marcação de "enviado" sem confirmação de entrega** (§2.4) — bug funcional: `GeraStatusAF()`
   descarta o retorno de `GeraXML()` e marca `ENVIADO='S'` mesmo em caso de falha de rede/timeout/
   resposta inesperada, tanto no ramo Oracle (`internet.prg:5616-5617`) quanto no DBF
   (`internet.prg:5640-5645`).
2. **Retry genérico desativado especificamente para este tipo de XML** (§2.5) —
   `monitorlc.prg:1427-1431` deleta pendências `pend_gan` do tipo `"AUTO_FAT"` em vez de reprocessá-las,
   com o comentário explícito de que esse tipo "não é mais utilizado" — mas o código que gera essas
   pendências (`SendWebService`/`GeraProcPend`) continua ativo e é chamado normalmente para o tipo
   `AUTO_FAT` sempre que o envio de `LSTSTATUS` falha (`ganlib3.prg:47456-47470`). Ou seja, o sistema
   ainda **tenta** gravar a pendência de retry, mas uma rotina de limpeza a descarta rotineiramente —
   **código morto por metade**: a geração da pendência não foi removida quando o consumo foi desativado.
3. **Expurgo cego por idade** (§2.6) — apaga registros de `LSTSTATUS` com mais de 30 dias sem checar se
   foram de fato entregues ao site, tanto no ramo Oracle quanto no DBF.
4. **Dezenas de chamadas de `GravaStatusAF` marcadas para descarte e nunca removidas** — o requisito
   `RFS36835 - REQ.01` (maio-junho/2019, "Eliminar VF e DF e Ajustar VF para Corporativo" — comentário
   textual em `trocas.prg:9031`) marcou explicitamente como `"(Descartar)"` as chamadas de
   `GravaStatusAF` para os status `"2"` (RM emitida), `"3"` (RM despachada), `"8"`/`"9"` (devolução) em
   pelo menos 15 pontos distintos (`ganlib2.prg:57526,57737`; `ganlib6.prg:14909-16979`, dez ocorrências;
   `extrai_garantias.prg:280,329,775,825`). Passados mais de 5 anos, nenhuma dessas chamadas foi de fato
   removida — permanecem ativas em produção, continuando a alimentar `LSTSTATUS` com eventos que a
   própria equipe de desenvolvimento, em 2019, já considerava candidatos a eliminação. Antes de portar
   esse comportamento para Java, **confirmar com o time de negócio se esses status (2/3/8/9) ainda são
   consumidos pelo site** ou se podem ser legitimamente omitidos na reescrita.
5. **`LSTSTATUS.ORIGEM="S"` provavelmente nunca ocorre** — ver §2.2; o valor real usado pelo código GAN
   para "veio do site" é `"E"`, contradizendo a suposição do levantamento de dados da Fase 1.
6. **Tag XML `PERIODO` sempre vazia** (§2.7) — campo declarado no contrato XML mas nunca preenchido em
   nenhum ponto do código; **[INFERÊNCIA]** vestígio de um campo que deixou de ser usado ou nunca chegou
   a ser implementado do lado GAN.
7. **Endpoint do web service hardcoded no fonte** (§2.7) — IP, porta e path do serviço SOAP estão
   embutidos em `DefineHostWS()` (`ganlib3.prg:48054-48080`), incluindo IPs de produção antigos deixados
   comentados como histórico — sem uso de tabela de parâmetros/régua para o endereço do host.
8. **Duplicação Oracle/DBF em múltiplos pontos** (§4.2, §4.3) — o padrão já observado em outros módulos
   deste sistema se repete aqui: blocos de código estruturalmente idênticos coexistem para o caminho
   Oracle (via `Query`/`QueryH`/hash) e o caminho DBF legado (via `DbSeek`/alias direto), aumentando a
   superfície de manutenção e o risco de divergência silenciosa entre os dois (uma correção aplicada a
   um ramo e esquecida no outro).
9. **Mensagem de alerta de conexão dirigida a usuário interativo em contexto batch** (§2.5) —
   `SendWebService()` chama `Alert("Erro de conexao.^Por favor tente novamente dentro de alguns
   instantes.")` (`ganlib3.prg:47445`) mesmo quando é acionado por `GeraStatusAF()`/`CapturaAF()`, que
   são rotinas batch tipicamente sem operador presente — **[INFERÊNCIA]** esse alerta provavelmente
   trava esperando `ENTER` num terminal sem ninguém para confirmá-lo, ou é silenciosamente descartado
   dependendo do modo de execução do xHarbour em batch; não foi possível confirmar o comportamento exato
   sem executar o sistema.

---

## 6. Pontos que exigem validação humana antes de reescrever em Java

1. **Confirmar se o site realmente não processa mais `AUTO_FAT`/`CARTAO_FEL` via `pend_gan`** (§2.5,
   §5.2) — se a integração de status de AF for portada com um mecanismo de retry "correto" por padrão
   (o que seria a escolha natural em Java), é preciso primeiro entender por que a equipe GAN desativou
   deliberadamente o retry para este tipo em 2019-2020 (via `monitorlc.prg`). Pode ser que o site tenha
   seu próprio mecanismo de reconciliação/polling que torna o retry do lado GAN redundante, ou pode ser
   que a perda de eventos de status seja um problema conhecido e aceito. Confirmar com o time de negócio
   e, se possível, com o time do site.
2. **Confirmar o valor real de `LSTSTATUS.ORIGEM`/`aforigin` em produção** (§2.2) — a discrepância entre
   o `"S"` documentado na Fase 1 (levantamento de dados) e o `"E"` encontrado no código de negócio da
   Fase 2 precisa ser resolvida com uma consulta a dados reais antes de definir o enum correspondente em
   Java.
3. **Decidir quais status de `GravaStatusAF` (2/3/4/8/9) realmente precisam ser portados** (§5.4) — a
   documentação de 2019 já sinalizava a maioria como candidata a remoção; portar 100% do comportamento
   legado sem essa checagem corre o risco de perpetuar uma integração que a própria Fast Shop considera
   obsoleta.
4. **Determinar se a perda de eventos de `LSTSTATUS` após falha de envio (§2.4, §2.6) é aceitável para
   o negócio ou se deve ser corrigida na reescrita** — este levantamento documenta o comportamento atual
   (perda silenciosa em até 30 dias), não uma recomendação; a decisão de manter ou corrigir esse
   comportamento na versão Java é do time de negócio/produto.
5. **`Verifica_estoque_AF()`** (`internet.prg`, chamada em `internet.prg:5464`) não foi lida em
   profundidade neste levantamento — é a função que decide se uma AF vinda do site pode ser atendida por
   estoque disponível (inclusive cross-CD/Cajamar, conforme comentário `internet.prg:5463`). Se a
   reescrita precisar do detalhe exato dessa decisão de disponibilidade, é necessário um levantamento
   dedicado a essa função.
6. **`GC_GerarReservaServ()`** (Gestão de Crédito, chamada em `loja.prg:12399` quando `GTAB="LC"` e
   condição de pagamento `"CL"`) não foi detalhada aqui — pertence ao domínio de Financeiro/Crédito, já
   possivelmente coberto por outro sub-tema da Fase 2; cruzar referência antes de portar o fluxo de
   venda de serviço de Lista de Casamento.
7. **Significado exato da condição de pagamento `"CL"`** (§4.1) não foi confirmado por nome completo no
   código-fonte, apenas inferido do contexto (`GTAB=="LC" .and. cz == "CL"`); validar com o cadastro de
   condições de pagamento (`TCPG_VEN` ou equivalente) antes de assumir o significado na reescrita.
8. **Confirmar se `extrai_garantias.prg` (§4.3) ainda é executado em produção** — a lógica especial de
   filial para `GTAB="LC"` só se aplica a garantias vendidas antes do corte `regua("_dtnfe")` (provável
   data de virada para NF-e, ocorrida há vários anos); se essa régua já passou há muito tempo e não há
   mais garantias novas caindo nessa condição, a regra pode ser puramente histórica/para dados antigos,
   não algo a portar para novas vendas — mas a rotina continua ativa (é um relatório sob demanda) e pode
   ainda ser usada para consultas de garantias antigas ainda dentro do prazo de repasse.
