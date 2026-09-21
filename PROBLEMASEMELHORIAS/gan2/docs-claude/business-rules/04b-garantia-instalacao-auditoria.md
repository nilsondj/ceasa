# Regras de Negócio — Garantia de Instalação e Auditoria de Serviço

> Reconstruído por leitura integral de `extservaud.prg`, `res_servicos.prg`, `caixa_db.prg` e por
> leitura orientada por grep (`faginst\|faglog`) em `caixa_at.prg`, `caixa_lib.prg`,
> `caixa_lib_old.prg`, seguida da leitura integral das funções encontradas. Para as bibliotecas
> `ganlib1-6.prg` foi feito grep de `FUNCTION`/`STATIC FUNCTION` por `garant|instal|faginst`,
> com leitura integral das funções candidatas em `ganlib3.prg` e `ganlib4.prg`. Duas funções de
> apoio centrais (`ValHoraCorte`, `DeletaOsRelacionadaAoAgendamento`) e o módulo `lib_serv.prg`
> (não listado no escopo original, mas referenciado por praticamente toda a lógica de FAGINST via
> os toggles `GI_NovaAgenda()`/`GI_AGENDA_VIA_API()`) foram lidos pontualmente porque são
> pré-requisito para entender corretamente o comportamento atual — sem eles a leitura de
> `caixa_lib.prg` seria enganosa (ver seção "Dois modelos de agenda" abaixo).
>
> Convenção: **[INFERÊNCIA]** marca dedução sem confirmação explícita no código. Mensagens de
> erro/alerta são citadas literalmente (grafia/acentuação exatas do código-fonte, que usa
> caracteres corrompidos em vários pontos por causa de encoding legado).

---

## 1. O que é "Garantia de Instalação" no GAN

"Garantia de Instalação" **não é** a garantia do produto (assunto de `Imp_Garantia`/SUSEP —
serviço `GSERV='G'`, seguro/garantia estendida regulado pela Superintendência de Seguros
Privados). É o processo de **venda e execução de um serviço de instalação técnica** (ar-
condicionado, eletrodoméstico embutido, TV, etc.) vinculado a uma NF de venda de produto, com
**agendamento de visita técnica** e **acompanhamento/auditoria da execução** até a baixa. No
código, o tipo de serviço é identificado pelo campo `FRSERV.GSERV`/`FRSERV_TMP.GSERV`:

| GSERV | Significado |
|---|---|
| `I` | Instalação (o foco deste documento) |
| `N` | NIO (Não Instalado/Optante — cliente optou por não receber a instalação, mas o produto que a exigiria continua rastreado) |
| `G` | Garantia (estendida, produto — fora do escopo, regulada por SUSEP) |
| `Y` | Suporte Digital |
| `K` | POSA |
| `X` | Assinaturas (FastPrime) |

Fonte: domínio `laServicos` em `extservaud.prg:12-16` (`{"GI","DI","I","instalacoes"}`,
`{"GT","DT","N","nio"}`, etc.) e uso de `GSERV$"IN"`/`aglinha=="IN"` disseminado em
`caixa_lib.prg`. O menu de opções do caixa trata `I` e `N` de forma unificada em vários pontos
("com vínculo e sem vínculo") — sinal de que Instalação e NIO compartilham o mesmo ciclo de
agenda (`FAGINST`).

## 2. Dois modelos de agenda: legado (FAGINST/FAGLOG) vs. API externa (GI/SI)

Este é o achado arquitetural mais importante do domínio. O sistema convive com **dois modelos de
agendamento de instalação simultâneos**, alternados por um parâmetro de sistema (`regua`), e todo
o código de `FAGINST`/`FAGLOG` só é executado quando o modelo legado está ativo:

- `GI_NovaAgenda()` (`lib_serv.prg:29-38`) retorna `.T.` quando a régua `_GI_NOVA_AGENDA` contém
  `"SIM"`. Quando verdadeiro, funções legadas de agenda são **desabilitadas** — ex.
  `ValidaReagendamento` retorna `.T.` imediatamente sem tocar `FAGINST`
  (`ganlib3.prg:66446-66448`: `If GI_NovaAgenda() // RFS 1975 - Desabilita função. Return .T. EndIf`).
- `GI_AGENDA_VIA_API()` (`lib_serv.prg:13288-13297`, régua `_GI_API_AGENDA`) indica que a
  **fonte da verdade do agendamento passou a ser um microsserviço externo** (`GI`/`SI` — "Gestão
  de Instalação"/"Serviço de Instalação", host `apidev.fastshop.com.br`, ver
  `statusservico.ch:64-141` — dezenas de endpoints `API_PATH_*` para consultar/gravar
  agendamento, base de instalação, OS, elegibilidade de produto, etc.).

Quando essas flags estão ativas, as tabelas locais `FAGINST`/`FAGLOG` deixam de ser
atualizadas e as operações equivalentes passam a ser feitas por API (`API_ConsultaDadosOS`,
`sGI_AlteraStatusDeletaPedido`, `GI_VinculaNotaFiscalNaOS`, `GI_LiberaAgendaInstal` com ramo API).
Prova direta de que o caminho `FAGINST` está sendo **desativado em produção**: em
`AnularServico` (`caixa_lib.prg`), todo o bloco que zerava `FAGINST` ao anular um serviço de
instalação está **comentado com o comentário explícito do autor**:

```
/* FAGINST - Nao eh mais usado   //IN80352286
If pnNota # 999999 ...
   ... (bloco inteiro de manutenção de FAGINST) ...
*/
```
Fonte: `caixa_lib.prg:26429-26562` (idêntico em `caixa_lib_old.prg`, ver seção 12).

Em `fCancelServico`, o equivalente **ainda está ativo** (não comentado) — ver seção 8 — o que
sugere uma migração incompleta/gradual: o fluxo de **cancelamento** ainda mantém `FAGINST`/
`FAGLOG` como efeito colateral, mas o fluxo de **anulação** já foi migrado 100% para a API
(incidente `IN80352286` citado no comentário). **[INFERÊNCIA]** Isso deve ser tratado como
comportamento transitório: para a reescrita em Java, o modelo correto a seguir é o **baseado em
API externa** (GI/SI); `FAGINST`/`FAGLOG` devem ser tratados como o modelo **legado em
desativação**, mantido só onde a régua `_GI_NOVA_AGENDA`/`_GI_API_AGENDA` ainda estiver desligada
para alguma filial/ambiente. **Recomenda-se validação humana** sobre se, na data da reescrita,
alguma filial/ambiente ainda opera no modelo legado, ou se já é 100% API.

## 3. Venda do serviço e agendamento inicial (FAGINST)

A venda do serviço de instalação/NIO grava um registro em `FRSERV_TMP` (staging do caixa) com
`GSERV IN {'I','N'}` e, no modelo legado, associa um agendamento via `GIDAGENDA` (chave lógica
`AGEI`, formada por `agtipo+aglinha+dtos(agdata)+agper+str(agseq,2)` — ver
`ganlib4.prg:416-420`, função `PosicionaFaginst()`). O agendamento em si mora em `FAGINST`, com
campos de endereço de instalação (`AGEND1-3`), data/período (`AGDATA`/`AGPER`), linha/especialidade
técnica (`AGLINHA`), instalador (`AGCODINST`/`AGUSINST`), e indicadores de e-mail e cobrança
(`AGMAILINS`, `AGMAILSUP`, `AGBOLETO`, `AGLANCCX`).

O código distingue explicitamente **"I" (com vínculo/GI = instalação de produto)** de **"N"
(NIO, sem vínculo)** por meio do campo `FAGINST.AGLINHA`: quando `AGLINHA == "IN"` o registro é
tratado como NIO/informática e não pode ser cancelado por um cancelamento de tipo `"I"`, e
vice-versa (padrão repetido em `caixa_lib.prg:26437-26447`, `27417-27427`, `41331-41341`,
`41397-41407`):
```
If cTipoSrv == "N"           //N=nio com vinculo e sem vinculo
   If FAGINST->aglinha # "IN"   //se for diferente de IN (informatica) nao cancela
      ...Loop (nao mexe neste registro)
ElseIf cTipoSrv == "I"        //I=GI com vinculo e sem vinculo
   If FAGINST->aglinha == "IN"   //se for IN (informatica) nao cancela
      ...Loop
```
Fonte: `caixa_lib.prg:26437-26447` (padrão repetido idêntico em pelo menos mais 3 pontos do
mesmo arquivo).

## 4. Confirmação/recebimento no caixa — RN202 (vínculo definitivo da NF ao agendamento)

Regra de negócio **explicitamente numerada no código** (`caixa_lib.prg:15336-15340`, função
`Gera_Mov`):

> **RN202** — Após a efetivação do recebimento do serviço no caixa, o sistema irá atualizar os
> dados do agendamento, substituindo na agenda o número do pedido de venda do produto pelo número
> do documento fiscal emitido.

Ou seja: o agendamento (`FAGINST`) é criado inicialmente vinculado ao **número do pedido**
(antes de a NF ser emitida); quando o serviço é efetivamente pago/lançado no caixa
(`GLANCCX := .T.`), o registro de `FAGINST` é atualizado para referenciar a **NF definitiva**
(`AGNF`, `AGSERIE`), fechando o vínculo `FAGINST ↔ NF`. Implementação:
```
faginst->AGNF    := nNumNotainst
faginst->AGSERIE := cSerieinst
faginst->AGLANCCX:= .T.
```
Fonte: `caixa_lib.prg:15351-15372` (função `Gera_Mov`). Um segundo ponto de mesma natureza —
para a Lei da Entrega (RFS1120) — está em `caixa_lib.prg:19257-19292` e `19333-19368` (função
`Gera_PKNota_Cx`), que além de atualizar `AGNF/AGSERIE` também grava `AGPEDIDO`/`AGTABELA` e, no
modelo novo, chama `GI_VinculaNotaFiscalNaOS(GCERT, gnf, gserie, gped)` — o equivalente via API
(corpo da função não encontrado nos arquivos lidos; provavelmente em outro módulo de integração
`api-*.prg` fora do escopo desta leitura). No modelo legado, a busca do agendamento antes da
efetivação usa uma chave curiosa (`"G"+left(gnserie,2)+substr(gnserie,14,8)+right(gnserie,2)`,
`caixa_lib.prg:19260`) que reconstrói a chave de `FAGINST` a partir de um campo de texto livre
(`FRSERV_TMP.GNSERIE`) — **[INFERÊNCIA]** provável workaround legado para relacionar o
agendamento quando ainda não existe `GIDAGENDA` estruturado.

## 5. Validação de reagendamento e horário de corte (modelo legado)

`ValidaReagendamento(cChave, nDocVinc, cCli, cLin, lReagenda, nRecnoAnt, lLibera, cTabela, cPn)`
(`ganlib3.prg:66423-66627`) é a rotina central de regras para **alterar a data de um
agendamento já existente**. Só executa quando `GI_NovaAgenda()` é falso (linha 66446-66448); do
contrário, é pass-through (retorna sempre `.T.`, i.e. no modelo novo a validação de reagendamento
é responsabilidade da API externa).

Regras identificadas (todas com mensagem literal ao usuário via `myalert`):
- **Não é permitido reagendar para o próprio dia**, exceto Equipe de Monitoramento:
  `"Reagendamento para o proprio dia, ^somente permitido para Equipe de Monitoramento da sua regiao! ^Ligue para o SAC: 3232-3232."`
  (`ganlib3.prg:66576`).
- **Não é permitido reagendar para data anterior a hoje**:
  `"Reagendamento com data inferior ao dia atual nao permitido, ^favor verificar com a Equipe de Monitoramento ^da sua regiao! Ligue para o SAC: 3232-3232."`
  (`ganlib3.prg:66582`).
- **Se já existe agendamento na mesma linha técnica** (`cLin == faginst->aglinha`) e o
  operador **não** é SAC nem Gerente da tabela de venda da NF, o reagendamento é bloqueado:
  `"Ja existe agendamento, o reagendamento, somente sera possivel ^ pelo Gerente da Tabela Vendedora! ^Ligue para o SAC: 3232-3232."`
  (`ganlib3.prg:66590`). Se for SAC/Gerente da tabela, é pedida confirmação interativa
  (`"Ja existe um agendamento, deseja reagendar ? "`) antes de liberar a data anterior.
- **Autorização por perfil**: "SAC" é definido por `myat(sen_nome,_sac) > 0` (lista de logins na
  régua `_sac`); "Gerente" por `myat(sen_nome,_gertb) > 0` cruzado com a tabela de venda do
  gerente (`SGANGER.GTAB`) contra a tabela da NF/pedido/cliente conforme o modo de busca
  (`cPn` = `"C"`=Cliente sem NF, `"N"`=NF, `"P"`=Pedido).
- **Existe agendamento com data igual ou anterior a hoje para o mesmo cliente/linha** (achado via
  `lAchouDtAnt`): bloqueia com
  `"Existe agendamento com data igual ou anterior a hoje, ^favor verificar com a Equipe de Monitoramento. ^Ligue para o SAC: 3232-3232."`
  (`ganlib3.prg:66610`).
- **Horário de corte para o dia seguinte** (`lAchouHCAmanha`) apenas bloqueia silenciosamente
  (sem mensagem própria nesse ramo — a mensagem é emitida por `ValHoraCorte`, ver abaixo).

Fonte: `ganlib3.prg:66423-66627`.

`ValHoraCorte(cTipo, dDataAgenda, lMensagem)` (`ganlib3.prg:67150-67199`) implementa a regra de
**corte de horário para alterar/agendar o FAGINST**: se a data do agendamento é o dia seguinte
(ou, aos sábados, a segunda-feira seguinte), há um horário-limite diferenciado por região —
`cHora_Corte1` para tipos `"N"`/`"R"` (**[INFERÊNCIA]** provável São Paulo/Rio de Janeiro, citado
em comentário `//indica são paulo e rio de janeiro`) e `cHora_Corte2` para as demais UFs (ambos
lidos via `regua(...)`, comparados contra `TimeToSec(Time())`). Mensagem ao ultrapassar o corte:
`"Entre em contato com a equipe de Monitoramento ^ultrapassou o horario de corte."`
(`ganlib3.prg:67171,67177,67187,67193`).

## 6. Liberação automática da agenda por timeout — `res_servicos.prg`

`res_servicos.prg` é um **job em lote** (rotina executada por agendador de tarefas, não tela
interativa — usa `Ambiente()`/`Ambiente_xHarbour()` e log em arquivo) cuja função é **derrubar
("bloquear" ou "liberar") reservas de agenda de instalação que passaram do prazo sem
confirmação**. Roda apenas quando `GI_NovaAgenda()` é falso — linha 28-30:
`If GI_NovaAgenda() Return NIL EndIf` — ou seja, **é um job exclusivo do modelo legado**, sem
equivalente encontrado no código GAN para o modelo API (presumivelmente o timeout de reserva é
responsabilidade do próprio microsserviço `GI`/`SI` no modelo novo). Usa lock de execução única
via `IsRunning("res_servicos.xhb")` para evitar concorrência.

Lógica (função `main()`, `res_servicos.prg:6-232`):
1. Varre `FAGINST` a partir do dia anterior (`dbseek(dtos(dDia_Atual-1))`, order 3 = por data).
2. **Ignora** (pula) registros: sem `AGHRINC`/`AGDTINC` preenchidos (processos antigos/legado);
   agendados pelo usuário de backoffice (`_COORDINST`/`_SAC_INSTAL`, régua composta em
   `_BACKOFFICE`); já com pagamento lançado (`AGLANCCX`); ou anteriores à implantação da "Lei da
   Entrega" (RFS18279, `AGDTINC < 02/02/2016`).
3. Para reservas **sem horário fixo** (`!AGBOLETO`, endereço não começa com `"BLOQUEADA"`): se já
   passou o tempo de tolerância (`_TEMPOAGENDA`, minutos) desde a inclusão (`ElapTime`):
   - Se a data do agendamento ainda está dentro de 1 dia (`agdata <= dDia_Atual+1`): **bloqueia**
     o slot (não libera de vez) — grava `AGNF:=999999`, `AGFIL:="TT"`,
     `AGEND1:="BLOQUEADA PELO RES_SERVICOS - {data} - {hora}"`, limpa `AGEND2/AGEND3`, marca
     `AGUSER` com o usuário do job. Log: `"Bloqueado"`.
   - Senão: chama `LiberaAgendaInstal(RecNo())` — libera de fato o slot para nova reserva.
     Log: `"Liberado"`.
   - Em ambos os casos, limpa `GIDAGENDA`/`GTURNO` em `FRSERV`/`FRSERV_TMP` quando a chave bate
     (`cKeyFrserv`/`cKeyFagInst`).
4. Para reservas **com boleto** (`AGBOLETO .and. !AGLANCCX`): se o tempo desde a emissão do
   boleto (`AGDTINC`) excede o prazo de vida do pedido (`LifeTimePedido("BO", AGTABELA, AGCLI)`),
   verifica (via `TLOJVF`/`TLOJFAT`) se a venda já foi remetida/cancelada/em fluxo 3 (VFLAG=3);
   se sim, libera a agenda pelo mesmo `LiberaAgendaInstal()`. Comentário do autor deixa claro que
   a alternativa de também "limpar" `FRSERV_TMP` foi cogitada e **comentada/desativada**:
   ```
   // remover dados da agenda da tabela FRSERV_TMP
   //FRSERV_TMP->(DbSetOrder(5)) // GIDAGENDA
   //If FRSERV_TMP->( DbSeek(...)) ... FRSERV_TMP->GIDAGENDA := Space(14) ... EndIf
   ```
   (`res_servicos.prg:207-217`) — **[INFERÊNCIA]** provável bug conhecido/pendência não resolvida:
   o job libera `FAGINST` mas deixa `FRSERV_TMP` com `GIDAGENDA` "solto" nesse ramo específico.

`LiberaAgendaInstal(nRecno)` (`ganlib4.prg:49214-49358`) é a rotina que efetivamente **limpa** um
registro `FAGINST` (zera `AGEMP`, `AGNF`, `AGFIL`, endereço, cliente, série, instalador, duração,
pedido, tabela, datas de inclusão, boleto e `AGLANCCX`; grava `AGUSER := SEN_NOME` como
"quem desagendou") e desvincula `FRSERV`/`FRSERV_TMP` (`GIDAGENDA`/`GTURNO` em branco), inclusive
via `UPDATE` SQL direto quando a filial já está em Oracle nativo (`SetaFilialPAF`). **Não grava**
`FAGLOG` — é uma limpeza silenciosa de slot, sem registro de auditoria explícito além do arquivo
de log texto (`zera_servicos.log`) escrito por `res_servicos.prg` via `GravaLogS()`
(`res_servicos.prg:235-249`), que registra filial, linha, período, data, NF, série, cliente, hora
de inclusão, pedido e tabela, com o rótulo `"Bloqueado"`/`"Liberado"`/`"CONDICAO BOLETO"`.

## 7. Anulação de um serviço de instalação — `AnularServico` (modelo legado desativado)

`AnularServico(lSemMsg, pnEmp, pcFil, pcTip, pnNota, pcSerie, pcCli, pnPed, pcTab, pcFilCx,
pnNumCX, pdDataCX, plTrocas, cMotivo_Dev_Produto, lCancAutom)` (`caixa_lib.prg:25576-26609`) é
usada para **desfazer um serviço que ainda não foi lançado/pago no caixa** (`glanccx = 0`) — ou
seja, "anular" difere de "cancelar" por ocorrer **antes** da efetivação financeira. Se o serviço
já está embutido no cupom (`gembut_cup`) e não é uma troca, a anulação é recusada com:
`"{Descrição do serviço} nao pode ser ANULADA pois esta Embutido na nota!"`; se não achou o
registro elegível: `"{Descrição do serviço} esta Lancado no caixa, EM TRANSITO..."`
(`caixa_lib.prg:25694-25701`).

Como descrito na seção 2, o trecho que manipulava `FAGINST` diretamente dentro de
`AnularServico` (limpar endereço/cliente/NF do agendamento e gravar `FAGLOG` tipo `"A"` via
`GravaAgendamento3Tela("A", ...)`) está **inteiramente comentado**, com o comentário do autor
`/* FAGINST - Nao eh mais usado //IN80352286 */` cobrindo `caixa_lib.prg:26429-26562`. No lugar,
para serviços de instalação/NIO (`pcTip $ "IN"`), o código ativo hoje consulta a agenda via API
externa quando `GI_AGENDA_VIA_API()`:
```
hRespAPI := si_gan_to_api( "GET", "GAN", "SCHEDULE", API_PATH_CONSULTA_CERTIF + certificado, .f. )
...
sGI_AlteraStatusDeletaPedido(nNum_OS, cCertif, cCodCli, .f., .t.)
```
Fonte: `caixa_lib.prg:26416-26427`.

## 8. Cancelamento de um serviço de instalação — `fCancelServico`

`fCancelServico(...)` (`caixa_lib.prg:26641-27642`, assinatura com 24 parâmetros) é a rotina
central e mais robusta de cancelamento de qualquer serviço vendido (garantia, seguro, instalação,
NIO, etc.), acionada tanto pelo caixa quanto pelo módulo de trocas (`lViaTrocas`) e pela tela de
"Garantias Pendentes" (seção 10). Regras específicas de **instalação** (`frserv->gserv == "I"`)
encontradas:

- **DMND0002237 REQ01 — Bloqueio por prazo desde a venda**: se o serviço de instalação tem mais
  dias desde `GDTVENGAR` do que o parâmetro `_DIAS_CANC_GI` (régua), o cancelamento é recusado:
  `"NAO E PERMITIDO O CANCELAMENTO DO ^ SERVICO DE INSTALACAO SUPERIOR A {N} DIAS"`
  (`caixa_lib.prg:26889-26893`).
- **DMND0002237 REQ04 — Bloqueio se a OS já foi executada**: quando `GI_AGENDA_VIA_API()`,
  consulta a API (`API_ConsultaDadosOS(0, "C_"+certificado)`) e, se `situationId ==
  STATUS_CONCLUIDO` (constante `3`, `statusservico.ch:35`), bloqueia:
  `"INSTALACAO NAO PODE SER CANCELADO ^ SERVICO JA EXECUTADO"` (`caixa_lib.prg:26894-26903`).
- **DMND0002237 REQ04 — Bloqueio se já existe documento fiscal emitido para o serviço**: consulta
  `fnfserv`/`fnfcontr` por `nchavesrv = frserv->gchaveserv`; se encontrado, bloqueia:
  `"INSTALACAO NAO PODE SER CANCELADO ^ SERVICO POSSUI DOCUMENTO FISCAL EMITIDO"`
  (`caixa_lib.prg:26905-26917`).
- **Regra legada por proximidade da data agendada** (só quando o operador é caixa/matriz —
  `lCaixa .or. lCaixaMtz` — e o serviço não é automação/quebra/etc.): se a data do agendamento
  (`faginst->agdata`) é anterior a "hoje + 2 dias", cancela é bloqueado:
  `"O servico deve ser cancelado em ate 2 dias do agendamento"` (`caixa_lib.prg:26920-26928`,
  usando `faginst->(DbSetOrder(2), DbSeek(...))` por empresa+filial+NF+série).
- **Regra geral de vigência** (para qualquer serviço `S_G_Q_V_A_C`, não específica de
  instalação, mas aplicável ao ciclo de garantia): se `Date() > frserv->gdtgarend` (fim de
  vigência), só cancela com privilégio especial `CANCELAR_FORA_VIGENCIA`; senão:
  `"Nao e possivel cancelar servico passado o periodo de vigencia."` (`caixa_lib.prg:26985-26989`).
- **Serviço já anulado/cancelado**: `"O Servico {cods} ja foi " + ("Anulado"|"Cancelado") + ".^ Inicie novamente o processo!"`
  (`caixa_lib.prg:26953`).

Quando o cancelamento é aprovado e o serviço é de instalação/NIO (`cTipoSrv $ "IN"`) **e** todos
os serviços do pedido foram escolhidos para cancelamento (`nContaEscolha==nTotalOriginal`), o
código **ainda ativo** (não comentado, ao contrário de `AnularServico`) executa a limpeza de
`FAGINST` e grava `FAGLOG` tipo `"C"` (Cancelamento):
```
FAGINST->agfil := "" ; FAGINST->agend1/2/3 := "" ; FAGINST->aguser := sen_nome
FAGINST->agcli := "" ; FAGINST->agnf := 0 ; FAGINST->agserie := Space(2)
FAGINST->agemp := 0  ; FAGINST->agpedido := 0 ; FAGINST->agtabela := ""
FAGINST->agdtinc := CTOD(SPACE(08)) ; FAGINST->aghrinc := "" ; FAGINST->agboleto := .F.
FAGINST->(DbUnlock())
nReg_FAGLOG := GravaAgendamento3Tela( "C", nCodEmp, cAgFil, nAgNf, cAgserie, FRSERV->gcli,
                                       FAGINST->Agper, ,,,,, FAGINST->agdata, , )
EnviaNetMailAgendamento(FRSERV->gtab, nReg_FAGLOG, "C")
```
seguido, no modelo novo, de `GI_LiberaAgendaInstal(...)` via API — com alerta se falhar:
`"Nao foi possivel liberar agenda de instalacao."` (`caixa_lib.prg:27482-27486`). Antes de
qualquer manipulação de `FAGINST`, é chamada `DeletaOsRelacionadaAoAgendamento()`
(`ganlib1.prg:34902-34944`), que apaga registros não concluídos em `FSERVOS` (Ordem de Serviço
vinculada por `FSERVOS.FOS == FAGINST.AGOS`, chave `Left(agos,7)`) e limpa os campos de execução
do agendamento (`agusinst`, `agos`, `agmbtipo`, `agmbgerado`, `aghrinicio`, `agduracao`,
`agnfemit`, `aginstdif`). Se há vínculo com NF (`FRSERV->gnf # 999999`), a rotina caminha por
todos os registros `FAGINST` daquela chave NF+filial+empresa+série aplicando essa limpeza em
cadeia (`Do While` percorrendo múltiplos agendamentos da mesma nota); se não há NF ainda
(`gnf==999999`), busca por chave alternativa que inclui `999999` como placeholder de NF.

Se **nem todos** os serviços do pedido foram selecionados para cancelamento
(`nContaEscolha != nTotalOriginal`), a agenda **não é tocada** e o operador recebe:
`"Entrar em contato com a equipe de Monitoramento ^para atualizar o agendamento do(s) serviço(s)."`
(`caixa_lib.prg:27561`) — **[INFERÊNCIA]** a atualização do agendamento (`FAGINST`) exige
consistência com o conjunto completo de itens/serviços do pedido; um cancelamento parcial não
tenta reconciliar a agenda automaticamente.

Fonte: `caixa_lib.prg:26641-27642`, especialmente `26880-26993` (validações) e `27405-27563`
(manutenção de `FAGINST`/`FAGLOG`).

## 9. Transferência de serviço entre notas fiscais — `TransfereServicoParaNovaNota`

`TransfereServicoParaNovaNota(cCertificado, nEmpNota, cFilNota, nNumNota, cSerieNota,
cCodProdNovo, lAlteraAgenda, lMsg)` (`caixa_lib.prg:41140-41479`) move um serviço vendido
(inclusive instalação/NIO) de uma nota fiscal para outra (ex.: quando a venda originalmente feita
como VF/MF é convertida em RM/VM). Regras específicas de instalação/NIO
(`frserv->gserv $ "INP"`, comentário: "Instalação, NIO e Entrega Programada" — esta última "não
está sendo usada" segundo o próprio comentário do código):

- Se `lAlteraAgenda` (o chamador optou por também mover a agenda) e a NF de origem do
  agendamento não é a NF-placeholder `999999`, localiza o(s) registro(s) `FAGINST` pela chave
  antiga (empresa+filial+NF+série), valida o horário de corte (`valhoracorte`, mesma função
  `ValHoraCorte` descrita na seção 5) e, se aprovado, **apaga a OS vinculada**
  (`DeletaOsRelacionadaAoAgendamento()`), **realoca** o agendamento para a nova NF
  (`FAGINST->agfil/agnf/agserie := (dados da nova NF)`) e grava `FAGLOG` tipo `"T"`
  (Transferência), com os campos `*Ant` preenchidos com os valores antigos:
  ```
  nReg_FAGLOG := GravaAgendamento3Tela( "T", FAGINST->Agemp, FAGINST->Agfil, FAGINST->Agnf,
                                         FAGINST->Agserie, FRSERV->gcli, FAGINST->Agper, ,
                                         cAgFilAnt, nAgNfAnt, cAgSerieAnt, ,
                                         FAGINST->Agdata, FAGINST->AgPer )
  EnviaNetMailAgendamento(FRSERV->gtab, nReg_FAGLOG, "T")
  ```
  (`caixa_lib.prg:41326-41373`, variante para NF ainda `999999` em `41390-41441`).
- No modelo novo (`GI_NovaAgenda()`), a mesma operação é feita chamando
  `GI_VinculaNotaFiscalNaOS(GCERT, gnf, gserie, gped)` em vez de tocar `FAGINST` diretamente
  (`caixa_lib.prg:41386-41388`, `41454-41456`).
- Se não é possível concluir automaticamente: `"Entrar em contato com a equipe de Monitoramento ^para atualizar o agendamento do(s) serviço(s)."`
  (`caixa_lib.prg:41461`, mesma mensagem da seção 8).
- Antes de tudo isso, a função também: bloqueia se o serviço já foi anulado/cancelado
  (`"O Servico {cods} ja foi " + ("Anulado"|"Cancelado") + "."`, `caixa_lib.prg:41181`); e, para
  garantia/seguro (não instalação), recalcula período de vigência (`PeriodoServico`) e marca
  `GTRANSF := .T.` com histórico da nota anterior (`GFILANT`, `GNFANT`, `GSERIEANT`).

Fonte: `caixa_lib.prg:41140-41479`.

## 10. Log de agenda/garantia (`FAGLOG`) — gravação e notificação

`FAGLOG` é uma tabela **append-only de auditoria** (nunca há `DbSeek`/`DbSetOrder` local sobre
ela no código lido — todo acesso de leitura é via `Query()` SQL) que registra **cada mudança de
estado de um agendamento `FAGINST`**: reagendamento, exclusão, cancelamento, anulação ou
transferência. A gravação é centralizada em uma única função:

```
Function GravaAgendamento3Tela(cTipo_faglog, nAgemp, cAgfil, nAgnf, cAgserie, cAgcli, cAgper,
                                nAgempant, cAgfilant, nAgnfant, cAgserieant, dAgdataAnt, dAgData,
                                cAgPerant)
   ...
   FAGLOG->(DbAppend())
   FAGLOG->Agemp/Agfil/Agnf/Agserie/AgCli/Agdata/Agper := (valores atuais)
   FAGLOG->Agempant/Agfilant/Agnfant/Agserieant/Agdataant/Agperant := (valores anteriores)
   FAGLOG->Agdataev := Date()      // data do evento de log
   FAGLOG->Agevento := cTipo_faglog // R, E, C, A ou T
   FAGLOG->Aghoraev := Time()
   FAGLOG->Aguserev := sen_nome    // usuario logado no GAN
   FAGLOG->(DbUnlock())
   Return FAGLOG->(RecNo())        // retorna o RecNo gravado, para uso posterior (ex. e-mail)
```
Fonte: `ganlib3.prg:66828-66889`.

**Vocabulário de `FAGLOG.AGEVENTO`** (confirmado tanto na gravação quanto na tela de consulta
`GeraTela3Agenda`, `ganlib3.prg:66681-66826`):

| Código | Significado | Onde é gravado |
|---|---|---|
| `R` | Reagendamento | (não encontrado grava ativo no escopo lido — provavelmente em `ValidaReagendamento`/telas de agenda fora do escopo desta leitura) |
| `E` | Exclusão | idem — apenas consumido na tela de histórico |
| `C` | Cancelamento | `fCancelServico` (`caixa_lib.prg:27461,27539`) |
| `A` | Anulação | **código comentado/desativado** em `AnularServico` (`caixa_lib.prg:26477,26542`) |
| `T` | Transferência | `TransfereServicoParaNovaNota` (`caixa_lib.prg:41359,41427`) |

Cada gravação de `FAGLOG` é seguida, na prática, de uma notificação por e-mail via
`EnviaNetMailAgendamento(cTabela_Agenda, nRegistro_faglog, cTipoAltera_faglog)`
(`ganlib3.prg:66892-66940+`), que resolve os destinatários a partir de dois grupos parametrizados
na régua GAN (`GANREGUA`): `_AGENDATABINST` (grupo de instalação da região da tabela de venda) e
`_AGENDATABLOJA` (grupo da loja da tabela de venda), filtrando pelas duas primeiras posições do
código da tabela (`cTabela_Agenda == Left(GANREGUA->RVALOR,2)`). Ou seja, **toda alteração
relevante da agenda de instalação dispara e-mail automático** para as equipes de instalação e da
loja responsáveis por aquela tabela de venda — mecanismo de auditoria/rastreabilidade operacional
além do registro em `FAGLOG`.

A tela de consulta de histórico (`MostraAgendamento3Tela`/`GeraTela3Agenda`,
`ganlib3.prg:66631-66826`) busca `FAGLOG` por **cliente** (quando a NF ainda é `999999`) ou por
**empresa+filial+NF+série** (ordenado por `AGDATAEV, AGHORAEV` — comentário do autor registra que
a ordem de exibição foi corrigida pelo RFS1120/"Lei da Entrega": antes ordenava só por
`AGEMP,AGFIL,AGNF,AGSERIE,AGDATA`, e a correção passou a ordenar cronologicamente pelo evento).
Para cada tipo de evento monta uma linha de texto formatada distinta (ex. para `"T"`:
`'E Fil NF     S  Data     Per  Emp.Ant. Fil.Ant  NF Ant Serie Ant'` — mostra os valores "antes"
ao lado dos "depois", confirmando visualmente que `FAGLOG` funciona como trilha de auditoria
"de-para").

## 11. Garantias pendentes — regra de equidade de produtos (`ganlib4.prg`)

Módulo específico de regra de negócio (comentários assinados "Carlos Delfeu — RFS13117 —
Melhoria em Serviços (garantia e seguros)", `ganlib4.prg:63996-64681`) que **bloqueia a
finalização de um novo pedido enquanto o cliente tiver garantias/seguros pendentes de ação** em
pedidos anteriores — regra de **"equidade de produtos"**: a quantidade de serviços de
garantia/seguro vinculados a um produto não pode exceder a quantidade líquida (comprada menos
devolvida) daquele produto que o cliente efetivamente possui.

Fluxo (`GarantiasPendentes()`, `ganlib4.prg:63996-64034`):
1. `PedidoObterGarantiasPendentes(cCodCli)` consulta `SRV_CONTROLE` por
   `SRV_ACAO = CONTROLE_SERVICO_PENDENTE` e `(SRV_STATUS = CONTROLE_STATUS_PENDENTE OR NULL)`
   para o cliente; para cada pendência achada, se a garantia ainda está vigente e paga
   (`GarantiaVigentePaga()`: `gserv $ 'S_G_Q_V' .and. empty(gstatus)`), monta um "hash de
   pendência" com produto, NF+série de origem, certificado, quantidade comprada/retornada
   (`GarantiaInfoPendencia()`, cruzando `FRSCOMP`/`FRSAID` pela chave `NF+série+produto`, mais
   tratamento especial para NF de tipo `'VF'`/`'MF'` que usa código de produto genérico `'99'`).
2. Se há pendências, mostra um browse interativo (`acaoSobreGarantias`) com colunas Filial,
   Movimento, Origem, Serviço, Certificado, Produto e uma coluna de **Ação** alternando
   `'Cancelar'`/`'Transferir'` a cada linha de dados (layout de 3 linhas por item:
   dado / separador / dado, controlado por `(RecNo-1) % 3`).
3. O usuário escolhe, por pendência: **Cancelar** (`actionCancelarGarantia`) ou **Transferir**
   (`actionTransferirGarantia`) — ou sair (`ESC` → `'CancelarAcao'` da tela, que aborta o
   pedido todo, com confirmação `sn('Deseja resolver os servicos pendentes?')`).
4. Após cada ação, `validarAcaoSobreGarantias(aInfo)` reavalia se, produto a produto
   (`produto+nfserie` como chave), a contagem de pendências ainda excede
   `comprados - retornados`; se sim, o laço se repete com o alerta
   `"Ainda existem servicos pendentes."` (`ganlib4.prg:64022`).

**`actionCancelarGarantia`** (`ganlib4.prg:64169-64236`): se o caixa de origem já está fechado
(`Srv_CaixaFechado(GCHAVECX)`), delega a `fCancelServico(...)` com `lCancAutom := .T.`
(cancelamento automático) e `cCertificado := frserv->gcert`; se o caixa **ainda está aberto**,
em vez de cancelar formalmente, **anula e estorna** o pagamento via `Estorna_AnulaServico(...)`,
após confirmação explícita do operador:
```
" Devido ao servico estar lancado em um Caixa em Aberto ^"
" sera estornado o pagamento e anulado o servico, ^"
" podendo ocasionar pendencia de caixa. ^"
" ^"
" Confirma a Anulacao deste servico? "
```
(`ganlib4.prg:64213-64219`).

**`actionTransferirGarantia`** (`ganlib4.prg:64239-64275`): só permite transferir a garantia
pendente para o **pedido atual** se (a) a garantia **não** foi enviada à seguradora
(`Empty(FrServ->genvstatus)`, senão: `"Servico ativo na seguradora!! ^ Utilize a opcao CANCELAR e realize uma nova venda."`);
(b) o pedido atual pertence à **mesma tabela de venda** do serviço original
(`Fcarped->cTab == Frserv->gTab`, senão: `"O pedido deve pertencer a tabela {tab}, Favor cancelar o Servico"`);
(c) a quantidade de garantias já vinculadas ao produto no pedido atual é **menor** que a
quantidade do produto no pedido (`nQtdGarantia < nQtdProduto`, senão:
`"Existem servicos em quantidade igual a quantidade de produtos neste pedido."`); e (d) o pedido
de fato contém unidades do produto (`nQtdProduto > 0`, senão:
`"Servico nao pode ser transferido. Nao atende regras de equidade de produtos."`).

Embora este módulo trate principalmente de garantia estendida/seguro (`GSERV $ 'S_G_Q_V'`), ele
compartilha infraestrutura e é relevante para instalação porque **impede a venda de um novo
pedido** enquanto pendências de serviço do cliente (incluindo potencialmente instalação, a
depender de como `SRV_CONTROLE` é populado por outros módulos fora do escopo desta leitura) não
forem resolvidas — **[INFERÊNCIA]**: o mecanismo `SRV_CONTROLE`/`CONTROLE_SERVICO_*` (constantes
em `statusservico.ch:17-25`) é genérico para "qualquer serviço", não exclusivo de garantia
estendida; recomenda-se validação humana sobre se serviços de instalação (`GSERV='I'`) também
passam por este fluxo de pendência na prática, ou se ficam de fora por não se enquadrarem em
`GarantiaVigentePaga()` (que testa `gserv $ 'S_G_Q_V'`, **sem** incluir `'I'`).

## 12. Auditoria de serviço externo — `extservaud.prg`

`extservaud()` (`extservaud.prg:5-670`) é uma **rotina de extração em lote (relatório CSV +
e-mail)**, não uma tela transacional — não altera dados, apenas lê e exporta. Objetivo: gerar,
sob demanda do operador (tela com filtro de tipo de serviço, período e e-mail de destino), um
arquivo CSV de auditoria para os tipos de serviço:

| Sigla venda | Sigla cancelamento | Tipo (`GSERV`) | Rótulo do arquivo |
|---|---|---|---|
| `GI` | `DI` | `I` | instalacoes |
| `GT` | `DT` | `N` | nio |
| `GY` | `DY` | `Y` | suporte_digital |
| `GK` | `DK` | `K` | posa |
| `AX` | `DX` | `X` | Assinaturas |

Fonte: `extservaud.prg:12-16` (array `laServicos`).

Fluxo: abre `FRSERV`/`AFRSERV` (área espelho — sufixo `A*` sugere uma segunda conexão/área lógica
para os mesmos dados, **[INFERÊNCIA]** possivelmente uma base "arquivo" histórica paralela à
base corrente, dado o padrão `tb("frserv",.f.,.f.,"afrserv","sercon")` que abre a mesma tabela
lógica sob outro alias/servidor `"sercon"`), `FAGINST`/`AFAGINST`, `TLOJFAT`, `FRSAID`,
`FRSERV_C`, `TCREC`, `TLOJMOV`, `FNFCONTR`, `FNFSERV`, `FRSDV`, `SCADGER`, `SCADCID`. Para cada
registro de `FRSERV`/`AFRSERV` no período informado com `GSTATUS <> "A"` (não anulado) e
`GSERV = cTipoServ`, gera uma linha do CSV com **48 colunas**, incluindo (cabeçalho literal,
`extservaud.prg:122`):
```
EMPRESA;FILIAL;SERVICO;CERTIFICADO;TABELA;PEDIDO;DT VDA INSTAL;CLIENTE;NOME;CPF;TIPO LOGRADOURO;
LOGRADOURO;NUMERO;COMPLEMENTO;BAIRRO;CIDADE;ESTADO;CEP;STATUS;TIPO DOC;NF;SERIE;DATA;COD SERV;
NF DEV SERV;FIL DEV SERV;DT DEV SERV;CX DEV SERV;COD PROD;NF DEV PROD;FIL DEV PROD;DT DEV PROD;
CX DEV PROD;CHAVE SERVICO;VALOR;CODIGO SAP SERV;DATA AGENDAMENTO;FILIAL NF INST;NF RPS;NF INST;
SERIE INST;DATA INST;STATUS NF INST;VALOR DEV;VALOR RETIDO;DATA DEV;COD SAP DEV;ENCARG.SERV.;
CUSTO DE REPOSICAO;NUMERO_OS;STATUS_OS
```

Pontos de negócio relevantes para o domínio de instalação/garantia:
- **Status exibido no relatório é derivado, não é `GSTATUS` puro**: se a vigência da garantia
  (`GDTGAREND`) já expirou, mostra `"Vig.Enc."` (vigência encerrada) independentemente do status
  real; se o status é `"C"` (cancelado), mostra vazio; senão mostra `GSTATUS` bruto (comentário
  do código referencia correção `IN91075300 — Harold — 27-04-2022`,
  `extservaud.prg:372`):
  `IIf(GDTGAREND < date(), "Vig.Enc.", IIf(GSTATUS="C","",GSTATUS))`.
- **Data de instalação/agendamento no relatório** (`lcInstala`) é obtida de forma dupla,
  refletindo os dois modelos de agenda descritos na seção 2: se `GSERV=="I"` e
  `GI_NovaAgenda()`, busca via `GI_RetDadosInstal(GCERT)` (API ou tabelas `GI_AGENDA`/`GI_OS`
  locais, ver abaixo); senão, varre `FAGINST`/`AFAGINST` pela chave
  `empresa+filial+NF+série`, filtrando por `AGCLI = GCLI .and. AGDATA >= GDTVENGAR` (só datas de
  instalação posteriores à venda).
- **Cancelamento do serviço de instalação/NIO no relatório busca o valor estornado** (`lnValCanc`,
  `lnRetCanc`, `ldDatCanc`, `lcSAPCanc`) em `TCREC`/`ATCREC` por `RDOCNUM=999999 .and.
  RDOCTIP=cServicoCanc` (quando ainda sem NF) ou por
  `Left(GCHAVECX,3)+NF+cServicoCanc` (quando já com NF), cruzando com `FRSERV_C` para o código de
  classificação contábil/SAP (`TIPOSERV+CODGRUPO`).
- **`DevProd`** (`extservaud.prg:672-727`) resolve o número da NF de devolução do **produto**
  associado ao serviço (via `SNFENTR` na própria NF de saída, ou `FRSDV`/`AFRSDV` por NF+produto)
  e localiza o lançamento de estorno em `TLOJMOV`/`ATLOJMOV` (filial, data do caixa, número do
  caixa) filtrando por `JCCLI = cliente .and. JVR < 0` (valor negativo = estorno). **`DevServ`**
  (`extservaud.prg:729-746`) faz o mesmo para a devolução do **serviço** em si.
- **`GI_RetDadosInstal(cCertificado)`** (`extservaud.prg:749-785`) é a ponte com o modelo novo:
  se `GI_AGENDA_VIA_API()`, chama `API_ConsultaDadosOS(0, cCertificado)` e só retorna dado se a
  situação for `STATUS_PRE_VISITA` (constante `1`); senão consulta diretamente as tabelas locais
  `GI_AGENDA`/`GI_OS` via SQL (`WHERE gi_os.certificado = ? AND gi_os.id_situacao = 1 AND
  gi_agenda.num_os = gi_os.num_os`) — **[INFERÊNCIA]** `GI_AGENDA`/`GI_OS` parecem ser uma
  **terceira via**, tabelas Oracle *locais* (não a API externa, mas também não `FAGINST`) usadas
  como cache/réplica do agendamento — possivelmente um estágio intermediário de migração entre o
  modelo `FAGINST` e a API pura. Não foi possível confirmar sua estrutura completa dentro do
  escopo desta leitura; recomenda-se investigação adicional antes de decidir a fonte de verdade
  para a reescrita.

O resultado final é escrito em `/home2/servicos/{rótulo}_{dataini}_{datafim}.csv` e enviado por
e-mail ao endereço informado (`ger_email`), com sufixo automático `@fastshop.com.br`. Em ambiente
de não-produção (`!AreaSistema("producao")`), o sistema força a redigitação do e-mail de destino
como proteção contra envio indevido a partir de ambiente de teste (`extservaud.prg:71-75`) —
**[INFERÊNCIA]** controle de segurança operacional para evitar vazar dados de cliente/relatórios
de teste para destinatários reais.

**Quem faz a auditoria / o que acontece se reprovado**: `extservaud.prg` em si é apenas
**extração de dados** — não há lógica de aprovação/reprovação dentro do arquivo. A "auditoria"
aqui é **externa ao GAN**: o CSV gerado é consumido por uma equipe/processo fora do sistema (via
e-mail) para conferência manual de instalações, NIOs, suporte digital, POSA e assinaturas
faturadas x pagas x devolvidas x estornadas. Não foi encontrado, no escopo lido, um fluxo de
"reprovação" que gere efeito automático de volta no GAN (ex. bloqueio de faturamento futuro) —
**[INFERÊNCIA]** a ação corretiva decorrente da auditoria é manual/fora do sistema.

## 13. Arquivos sem lógica de negócio relevante ao domínio (conforme pedido, registrado explicitamente)

- **`caixa_db.prg`** (96 linhas): **inteiramente desativado**. A única linha executável é
  `Alert("Rotina desativada!")` (`caixa_db.prg:3`); todo o resto do arquivo é um bloco de
  comentário (`/* ... */`) com uma rotina antiga de **diagnóstico de índice/chave corrompida**
  (percorre uma lista de ~56 tabelas, entre elas `"faginst"` na posição 43, testando se uma chave
  de pesquisa é encontrada igualmente em todas elas). O comentário no topo do arquivo
  (`caixa_db.prg:2`) atribui a desativação a "Bruno Pereira — 09/08/2019 — RFS36907 — Projeto
  Oracle — Aumentado campo para 2 caracteres" — sugere que a rotina foi desativada durante a
  migração para Oracle e nunca reativada. **Não contém nenhuma regra de negócio de garantia de
  instalação** além de citar `"faginst"` como um nome de tabela em uma lista genérica de
  diagnóstico; não há necessidade de portar esta rotina.
- **`caixa_at.prg`** (5228 linhas): apenas **abre a tabela `FAGINST`** como parte da rotina de
  abertura de todas as tabelas usadas pela tela de atendimento de caixa
  (`aviso(23,1," Abrindo FAGINST...") ; tb("faginst")`, `caixa_at.prg:302-303`) — sem nenhuma
  leitura/escrita de campos de `FAGINST`/`FAGLOG` no restante do arquivo. A lógica de negócio
  real sobre `FAGINST` roda nas funções de `caixa_lib.prg` chamadas a partir desta tela (área de
  trabalho compartilhada). Não há regra própria a documentar aqui.
- **`caixa_lib_old.prg`** (45678 linhas): é uma **cópia paralela/desatualizada** de
  `caixa_lib.prg` — mesma estrutura de procedures `caixa1`...`caixa21` e as mesmas funções
  `AnularServico` (linha 25542, praticamente idêntica), `fCancelServico` (linha 26607) e os
  mesmos 270 pontos de uso de `faginst`/`faglog` (contra 269 em `caixa_lib.prg`). Confirmado por
  amostragem que este arquivo está **defasado**: não contém nenhuma das regras `DMND0002237`
  (bloqueios de cancelamento por prazo/OS concluída/NF emitida, seção 8) presentes em
  `caixa_lib.prg`, embora já tenha a arquitetura `GI_NovaAgenda()`/`GI_AGENDA_VIA_API()`. **Não
  foi documentado em separado** porque toda regra de garantia de instalação nele contida é um
  subconjunto mais antigo do que já está descrito nas seções 7-9 a partir de `caixa_lib.prg`.
  **[INFERÊNCIA]** provavelmente um backup/branch histórico mantido no repositório por segurança,
  não o código executado em produção — **recomenda-se confirmação humana** de que
  `caixa_lib.prg` (e não `caixa_lib_old.prg`) é de fato o fonte compilado/publicado atualmente.

## 14. Mensagens de erro/alerta literais — índice de referência rápida

| Mensagem literal | Contexto | Fonte |
|---|---|---|
| `NAO E PERMITIDO O CANCELAMENTO DO ^ SERVICO DE INSTALACAO SUPERIOR A {N} DIAS` | Cancelamento fora do prazo (`_DIAS_CANC_GI`) | `caixa_lib.prg:26891` |
| `INSTALACAO NAO PODE SER CANCELADO ^ SERVICO JA EXECUTADO` | OS já concluída (API) | `caixa_lib.prg:26899` |
| `INSTALACAO NAO PODE SER CANCELADO ^ SERVICO POSSUI DOCUMENTO FISCAL EMITIDO` | NF de serviço já emitida | `caixa_lib.prg:26914` |
| `O servico deve ser cancelado em ate 2 dias do agendamento` | Regra legada de proximidade da data agendada | `caixa_lib.prg:26924` |
| `Nao e possivel cancelar servico passado o periodo de vigencia.` | Vigência expirada, sem privilégio `CANCELAR_FORA_VIGENCIA` | `caixa_lib.prg:26987` |
| `O Servico {cods} ja foi Anulado/Cancelado.^ Inicie novamente o processo!` | Serviço já processado | `caixa_lib.prg:26953`, `41181` |
| `Entrar em contato com a equipe de Monitoramento ^para atualizar o agendamento do(s) serviço(s).` | Cancelamento/transferência parcial não reconcilia a agenda | `caixa_lib.prg:27561`, `41461` |
| `Nao foi possivel liberar agenda de instalacao.` | Falha ao chamar `GI_LiberaAgendaInstal` via API | `caixa_lib.prg:27484` |
| `Reagendamento para o proprio dia, ^somente permitido para Equipe de Monitoramento...` | Reagendamento no próprio dia | `ganlib3.prg:66576` |
| `Reagendamento com data inferior ao dia atual nao permitido...` | Reagendamento retroativo | `ganlib3.prg:66582` |
| `Ja existe agendamento, o reagendamento, somente sera possivel ^ pelo Gerente da Tabela Vendedora!...` | Conflito de agenda, sem alçada | `ganlib3.prg:66590` |
| `Existe agendamento com data igual ou anterior a hoje, ^favor verificar com a Equipe de Monitoramento...` | Conflito de agenda já vencida | `ganlib3.prg:66610` |
| `Entre em contato com a equipe de Monitoramento ^ultrapassou o horario de corte.` | Corte de horário (`ValHoraCorte`) | `ganlib3.prg:67171/67177/67187/67193` |
| `Ainda existem servicos pendentes.` | Pendência de garantia não resolvida | `ganlib4.prg:64022` |
| `Servico ativo na seguradora!! ^ Utilize a opcao CANCELAR e realize uma nova venda.` | Transferência bloqueada, já enviado à seguradora | `ganlib4.prg:64251` |
| `O pedido deve pertencer a tabela {tab}, Favor cancelar o Servico` | Transferência exige mesma tabela de venda | `ganlib4.prg:64255` |
| `Existem servicos em quantidade igual a quantidade de produtos neste pedido.` | Regra de equidade de produtos | `ganlib4.prg:64269` |
| `Servico nao pode ser transferido. Nao atende regras de equidade de produtos.` | Regra de equidade de produtos | `ganlib4.prg:64272` |
| ` Devido ao servico estar lancado em um Caixa em Aberto ^ sera estornado o pagamento e anulado o servico...` | Anulação com estorno automático, caixa aberto | `ganlib4.prg:64213-64219` |

## 15. Pontos que exigem validação humana antes de virar código

1. **Qual modelo de agenda está realmente ativo em produção hoje** — legado (`FAGINST`/`FAGLOG`)
   ou API (`GI_NovaAgenda()`/`GI_AGENDA_VIA_API()` = "SIM")? A reescrita em Java deveria, na
   melhor hipótese, implementar **apenas** o modelo API (tratando o GAN como consumidor/gravador
   de FAGINST só para relatórios históricos), mas isso precisa ser confirmado com o time de
   negócio/arquitetura antes de descartar a lógica `FAGINST`.
2. **`GI_AGENDA`/`GI_OS`** (tabelas Oracle locais usadas por `GI_RetDadosInstal` quando a API não
   está ativa, `extservaud.prg:778-782`) não foram mapeadas nesta leitura — parecem ser uma
   terceira fonte de dados de agendamento além de `FAGINST` e da API externa. Necessário
   levantamento de schema/uso antes de decidir a fonte de verdade única no sistema novo.
3. **`FRSERV_TMP` pode ficar com `GIDAGENDA` "solto"** no ramo de boleto de `res_servicos.prg`
   (código de limpeza comentado, seção 6) — confirmar se isso é um bug conhecido tolerado ou algo
   a corrigir na reescrita.
4. **Funções não localizadas nos arquivos lidos** (prováveis em módulos de integração API fora do
   escopo desta tarefa): `GI_VinculaNotaFiscalNaOS`, `si_gan_to_api`, `sGI_AlteraStatusDeletaPedido`,
   `API_ConsultaDadosOS`, `TrataRetornoAPI`. Recomenda-se leitura de `lib_serv.prg` (28054 linhas,
   módulo "GI" completo, não lido integralmente aqui) e dos arquivos `api-*.prg` num levantamento
   dedicado antes de projetar a integração externa em Java.
5. **`GarantiasPendentes` (seção 11) testa `gserv $ 'S_G_Q_V'`**, que não inclui `'I'`
   (instalação) — confirmar com o negócio se pendências de instalação passam por outro fluxo de
   bloqueio de pedido, ou se de fato ficam fora dessa validação de equidade de produtos.
6. **`caixa_lib_old.prg` vs `caixa_lib.prg`**: confirmar qual é o fonte real em produção antes de
   assumir que `caixa_lib_old.prg` pode ser ignorado por completo na reescrita.
7. **Prazos e réguas parametrizadas** citadas (`_DIAS_CANC_GI`, `_TEMPOAGENDA`, `_GI_NOVA_AGENDA`,
   `_GI_API_AGENDA`, `cHora_Corte1`, `cHora_Corte2`, `_sac`, `_gertb`, `_AGENDATABINST`,
   `_AGENDATABLOJA`, `_BACKOFFICE`) são todas resolvidas em tempo de execução via `regua(...)`
   (tabela de parâmetros `GANREGUA`) — seus valores atuais não fazem parte do código-fonte e
   precisam ser extraídos do banco de produção para a reescrita ter os mesmos limiares de negócio.
