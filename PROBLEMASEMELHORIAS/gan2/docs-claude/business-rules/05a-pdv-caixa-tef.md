# Regras de Negócio — PDV, Caixa Financeiro e TEF (Pagamento com Cartão)

> Reconstruído por engenharia reversa do código-fonte `.prg` (xHarbour/Harbour) do GAN (ERP Fast Shop
> S.A.), banco Oracle. Pré-requisitos lidos: `docs-claude/data-model/09-vendas-comissoes-metas-pdv-tef.md`
> (modelo de dados de TLOJTEF/TLOJTRCX/TLOJFAT/TLOJVF/TLOJVFCP/TEFSITE/TTEFACU/TSITECRED) e
> `docs-claude/business-rules/00-cadastros-indice.md` (formato de referência, piloto aprovado da Fase 2).
> Este documento cobre **regras de negócio** (fluxos, validações, mensagens, cálculos), não o modelo
> de dados. Toda informação deduzida sem confirmação explícita no código está marcada **[INFERÊNCIA]**.
> Citações no formato `arquivo.prg:linha` ou nome de função.
>
> **STATUS: DOCUMENTO SUBSTANCIALMENTE COMPLETO, COM LACUNAS PONTUAIS IDENTIFICADAS.** A apuração foi
> dividida entre múltiplos agentes de pesquisa cobrindo arquivos/funções diferentes (`caixa_lib.prg`
> — motor de fechamento/TEF/integrações — e `caixa.prg` — formas de pagamento adicionais e
> faturamento antecipado/venda futura). A maior parte do conteúdo abaixo já foi confirmada por
> leitura direta de corpo de função. A lacuna que permanece genuinamente crítica é o motor de
> autorização TEF em tempo real (`ChamaSitef` e correlatas) — ver item 1 da seção "Lacunas
> conhecidas / pendências" ao final do documento. **Não tratar a ausência de uma seção como "a
> regra não existe"**, apenas como "ainda não lida".

---

## Visão geral do domínio

O ciclo de pagamento no PDV gira em torno de um "carrinho" de lançamento identificado por um código
de transação temporário `trcod` (gerado por `GetTrCod()`, `caixa_lib.prg:11326-11338`), e de três
tabelas centrais que fluem em cascata:

- **TLOJTRCX** — o "carrinho" de formas de pagamento digitadas na tela do caixa (uma linha por
  parcela/forma). Campo-chave para o motor de casamento: `ttip` (tipo de forma de pagamento, ver
  tabela abaixo), `ttrans` (tipo de transação), `tbco` (banco/bandeira), `tvr`/`tenc_cp` (valor
  principal/encargos), `tind`/`ttind` (parcela atual/total), `tlanc` (flag "já casado com contas a
  receber"), `tvrac` (valor já acumulado/casado), `tped`/`ttab` (pedido/tabela de origem).
- **TLOJTEF** — um registro por NSU/documento de cartão (TEF físico), controlando o valor autorizado
  (`tvr`) vs. aplicado (`tvraplic`) a notas fiscais, permitindo reaproveitar "sobra" de um mesmo NSU
  em múltiplas notas/pedidos do mesmo cupom.
- **TLOJLANC** (contas a receber "em aberto" do pedido, uma linha por parcela/documento a receber) e
  **TLOJMOV** (livro-razão contábil final do movimento de caixa, uma linha por lançamento, com conta
  contábil `jconta`, valor `jvr`, encargos `jenc_cp`, banco `jbco`, transação `jtrans`, chave da
  NF/pedido).
- **TEFSITE** — ponte entre pagamento originado no site/e-commerce e o pedido físico da loja
  (`status`: `"P"` pendente, `"*"` processado/reprocessável, `"C"` concluído/confirmado), com suporte
  a múltiplos meios de pagamento (`meiopgto`: PIX, boleto, TLV, cartão, giftcard) além de TEF puro.
- **TTEFACU** — espelho/acumulador histórico de TLOJTEF (regra exata de migração entre as duas
  tabelas não confirmada nesta apuração).
- **TSITECRED** — crédito/estorno gerado a partir de pedido de site, conciliado com `TCREC`.

Tabela de códigos `TTIP` (tipo de lançamento em `TLOJTRCX`), reconstruída a partir do `Do Case` em
`Gera_Mov` (`caixa_lib.prg:13684-13704`) e reforçada em vários outros pontos do código:

| ttip | Significado |
|---|---|
| 1 | Dinheiro |
| 2 | Cartão TEF (crédito, normalmente) |
| 3 | Cartão POS/manual (débito, normalmente; banco 69 é tratado como bônus) |
| 4 | Cheque (`ttrans`: 3 = à vista, 6 = a prazo) |
| 5, 7 | Financeira/Consórcio financeiro |
| 6 | Bônus/Buyback/Tradeup |
| 8 | Boleto sem registro — descartado no fechamento |
| 9 | Devolução em dinheiro/crédito (troco) |
| 10 | Quebra de caixa (QB) |
| 11 | BB — Consórcio Banco do Brasil |
| 12 | BG — Consórcio BMG |
| 13 | MP — Match Point |
| 14 | VL — Venda Leasing/outros consórcios |
| 15 | TP — ORM |
| 16 | Cobrança escritural — descartado no fechamento |
| 17 | GP — Consórcio GMP2 |
| 18 | Cartão BNDES (DS) / SRM (SR) |
| 19 | PIX |
| 20 | Devolução de crédito de lista (CRED.LST / troco de Lista de Casamento) |

(Fonte: `caixa_lib.prg:13684-13704` e ocorrências correlatas em `LancNSU_tlojtrcx`,
`caixa_lib.prg:23829-24018`.)

---

## 1. Lançamento das formas de pagamento no fechamento do pedido/cupom

Esta seção cobre o motor que transforma o que o operador digita na tela do caixa (dinheiro, cartão,
cheque, financiamento, devolução) em lançamentos definitivos de `TLOJTRCX` → `TLOJLANC` → `TLOJMOV`.
Fonte principal: `caixa_lib.prg`, funções `Gera_TLojMov` (10143-11062), `gera_rec` (11344-11742),
`Lib_Dev` (11743-11886), `Lib_Ped` (11887-12039), `RemoveNSU` (12052-12082), `GeraTrcxSum`
(11248-11325), `Desm_Rec` (12325-12524), `atualiza_mov` (12525-12630), `Gera_Mov` (12631-15523),
`Gera_TLojMov_Devolucao` (15524-16786), `RecTefSite_Lanca` (16787-17128), `LancaDinheiro`
(23313-23434), `LancaTEF` (23435-23734), `LancaPOS` (23735-23828), `LancNSU_tlojtrcx`
(23829-24018), `fn_ManutPOS`/`ValidaNSU` (24019-24525), `LancaCheque` (24923-25129),
`LancDV_tlojtrcx` (43380-43442), `ApuraCartoes` (42932-43055), `Cartao_Deb_Pago` (43056-43106).

### 1.1 Telas de lançamento por forma de pagamento

**Dinheiro** (`Procedure LancaDinheiro`, `caixa_lib.prg:23313-23434`): consolida múltiplos registros
`ttip==1` pré-existentes em um único antes de pedir novo valor; ESC com registro existente pergunta
`"Voce quer Eliminar a Informacao Dinheiro [sn]:"`. **Regra de limite para consumidor não
identificado**: se o cliente do pedido é `"CONSUMID"` e o valor digitado é maior que R$ 9.999,00,
bloqueia com a mensagem literal:
> `"Recebimento dinheiro CONSUMIDOR nao pode ultrapassar^R$9.999,00"` (`caixa_lib.prg:23388-23404`)

— regra fiscal/compliance provavelmente ligada a limites de identificação de cliente em vendas de
alto valor em dinheiro.

**Cartão via TEF** (`Procedure LancaTEF`, `caixa_lib.prg:23435-23734`): dispara a transação real na
maquininha via a função de baixo nível `tefnew(...)` (não está em `caixa_lib.prg` — fora do escopo
lido nesta rodada). Regras:
- **Bloqueio para lojas PAF-ECF**: se `SetaFilialPAF(ffir)`, a opção está desabilitada com a
  mensagem `"Esta opcao esta desabilitada.^ Esta loja utiliza o aplicativo Fast PAF !!!"`
  (`caixa_lib.prg:23455-23458`) — lojas com o aplicativo Fast PAF usam outro fluxo fiscal e não
  lançam TEF físico por aqui.
- Seleção de parcelamento: se há mais de uma condição de parcelamento disponível, pede ao operador
  (`"Temos com as parcelas: ... Qual:"`), identificando também cartões "Fast Pay" (Platinum/Black)
  via `EhCPFastPay` (`caixa_lib.prg:23469-23520`, ticket `DMND0001476`).
- **Interpretação do retorno de `tefnew`** por posição fixa na string: `left(ret,1)` em `"1"`/`"2"` =
  aprovado (monta parcelas a partir de `val(substr(ret,13,2))`, ratea encargos com ajuste de
  diferença na primeira parcela); `left(ret,1)=="9"` = cancelamento (grava as mesmas parcelas com
  `tvr` **negativo**, ou seja, estorno é representado como lançamento espelho de sinal invertido, não
  como exclusão) (`caixa_lib.prg:23629-23660`).
- Se a transação falha, mensagem literal `"Transacao TEF nao foi concluida com sucesso!"`.
- Campo "Terceiro" (titular do cartão, se diferente do cliente do cupom) é obrigatório, salvo quando
  o nome do cliente contém `"CONSUM"`.
- **Integração SUSEP**: se há pedidos vinculados a produto de seguro, grava log via `Log_POS(...)`
  para cada pedido — rastreabilidade regulatória (`caixa_lib.prg:23719-23728`).

**Cartão via POS manual/desatendido** (`Procedure LancaPOS`, `caixa_lib.prg:23735-23828`): usada
quando o operador digita manualmente o NSU impresso no comprovante físico (sem integração TEF
direta), suportando múltiplos cartões no mesmo cupom. Regras:
- Validação SUSEP (régua `_LIGA_SUSEP`): se inválido, `"Codigo invalido ! Ha inconsistencias no
  pedido. "`.
- **Campanha Bradesco**: se há campanha ativa e ainda não confirmada, verifica se o BIN do cartão
  está cadastrado em `FCAMP_BIN` e se o valor mínimo (régua `_nVrCampBradesco`) foi atingido
  (`caixa_lib.prg:23792-23804`).
- Validação Fast Pay via `ValidaPosFastP()`; se falhar, `"Cartão não permitido para esse pedido"`.
- Ao confirmar, delega a gravação para `LancNSU_tlojtrcx`.

**Cheque** (`Procedure LancaCheque`, `caixa_lib.prg:24923-25129`): sugere o próximo número de cheque
incrementando o anterior digitado; pergunta obrigatoriamente `"Cheque A (V)ista ou (P)re datado ?"`;
vencimento à vista calculado por `dtchqavista(ffir, date())` (regras de compensação por filial),
vencimento pré-datado limitado entre data mínima e um limite máximo configurado (`dtlim_h`). Valor
do cheque deve satisfazer `vx1>0 .and. vx1<=vx+10` — **tolerância de R$ 10,00 acima do saldo
devido**, provavelmente para arredondamento de troco (`caixa_lib.prg:25101`). Grava `ttip:=4`,
`tbco:=51`, `ttrans := IIf(cAVPRe="P", 6, 3)`.

**Crédito de devolução via televendas** (`Function LancDV_tlojtrcx`, `caixa_lib.prg:43380-43442`):
gera lançamento de crédito de devolução (`BIL_CREDIT_DV`) direto em `TLOJTRCX`, sem tela interativa.
Elegibilidade: título (`TCREC`) deve existir, não estar baixado, não ter `RTRANSACAO` preenchida
(evita reaproveitar crédito já consumido), ter `RVAL < 0` (só créditos a favor do cliente) e não ser
da tabela `"LC"` (Lista de Casamento tem fluxo próprio). **Regra de segurança de titularidade**: só
aplica se `ruserbx == "site"` OU o pedido do TEF Site confere com a instrução gravada no título —
evita que um crédito de devolução de um pedido seja indevidamente aplicado a outro
(`caixa_lib.prg:43411`, comentário "melhoria uso do credito direto do site caso pedido seja o
correto").

### 1.2 Gravação efetiva em TLOJTRCX (`LancNSU_tlojtrcx`, `caixa_lib.prg:23829-24018`)

Recebe o array de cartões digitados/recebidos e grava um registro `TLOJTRCX` por parcela:
- **Rateio de encargos entre cartões**: para cada cartão, calcula sua fração proporcional dos
  encargos totais (`Divide(encargoTotalDaCondicao * valorDoCartao, totalBrutoDaCondicao, 2)`); a
  diferença de arredondamento é jogada no **primeiro cartão com encargo > 0**
  (`caixa_lib.prg:23838-23880`).
- Remove `TLOJTRCX` anteriores da mesma transação antes de regravar (exceto tipos especiais `'SUB
  HAB'`, `'BONUS'`, `'TRADEUP'`, `'BONUS BB'`) — evita duplicidade em reprocessamento.
- Última parcela absorve a diferença de arredondamento do cálculo `round((valor-encargo)/parcelas,2)`.
- **Regras de tipo especial por banco/meio de pagamento**, aplicadas em cascata:
  - Banco `69` → `ttip:=6` (bônus).
  - Condição `"DS"` (via TEFSITE) → `ttip:=18`, `tdoc:="BNDES"`, vencimento `+30` dias, `tbco:=30`.
  - Condição `"SR"` (via TEFSITE) → `ttip:=18`, `tdoc:="SRM"`, `tbco:=35`.
  - NSU literal `"PIX"` → `ttip:=19`.
  - `cMeio_pag = 'LJ'` → `ttip:=20` (crédito de lista), `tbco:=47`.
  - Banco `65` (condição SB) → `ttip:=6`, `tdoc:='TRADEUP'`.
  - `cMeio_pag = "5120"` → `ttip:=6`, `tdoc:="BONUS BB"`, banco definido pela régua `_BUYBACK_BANCO`.

### 1.3 Validação de NSU (`ValidaNSU`/`fn_ManutPOS`, `caixa_lib.prg:24019-24525`)

- NSU deve começar com `"C"`; senão: `"Numero de Documento invalido !!^Digite C e ENTER ou C e o
  No.do NSU ou ESC p/cancelar..."`.
- Modo "Top Prêmio" manual sem NSU real (restante do NSU é zero): bloqueado em lojas PAF com
  `"Informe o NSU.^ Esta loja utiliza o aplicativo Fast PAF !!!"`; caso contrário gera NSU fictício
  `"CARTAO  "` e, para banco `58` (Top Prêmio), verifica se já existe um Top Prêmio em aberto para o
  cliente e pergunta se deseja reutilizá-lo.
- NSU duplicado na mesma transação: `"Documento TEF ja informado nesta transacao ..."`.
- **Split de TLOJTEF quando o saldo não cobre o valor necessário**: se o TEF localizado tem saldo
  (`TVR-TVRAPLIC`) menor que o necessário, o sistema **duplica** o registro `TLOJTEF` (via
  `dbappend`), ajustando o original para o valor já aplicado — permite que múltiplas notas consumam
  partes de um mesmo NSU (`caixa_lib.prg:24437-24512`).

### 1.4 Motor central de casamento pagamento × pedido (`Function Gera_Mov`, `caixa_lib.prg:12631-15523`)

É a função "guarda-chuva" chamada ao fechar o cupom/pedido no caixa. Orquestra devolução, transferência
de cortesias entre notas, o motor de casamento por prioridade, a geração final do TLOJMOV, impressão
de contratos de garantia/seguro, emissão de NF de serviço automática e integrações (Gestor de
Crédito, VTEX).

**Ordem de prioridade fixa do casamento** entre `TLOJTRCX` (não casados) e `TLOJLANC` (parcelas a
receber), repetida em até 20 passes para lidar com múltiplos documentos/pedidos no mesmo cupom
(`caixa_lib.prg:13657-14996`):

1. Boleto sem registro (`ttip=8`) e Cobrança escritural (`ttip=16`) são **descartados** antes de
   qualquer casamento.
2. Dinheiro (`ttip=1`→condição `"98"`), Bônus (`ttip=6`), consórcios/BNDES (`ttip=11..18`) e PIX
   (`ttip=19`) — cada um casado em **um único passe**.
3. Devolução — condição `"00"` ou `"CL"` (`ttip 9 ou 20`).
4. ORM — condição `"TP"` (`ttip=15`).
5. Cheque à vista (`ttip=4 .and. ttrans=3`) — casa só com condição `"00"`.
6. Cheque a prazo com casamento exato de parcela e vencimento (`ttip=4 .and. ttrans=6`).
7. Cheque a prazo com tolerância de vencimento de até 10 **dias**.
8. Cheque "de qualquer forma" — última tentativa, sem restrição de parcela/vencimento.
9. Financeira (`ttip in (5,7)`) — exige condição na régua `_PgtoFin` e banco em `_BcoFin`.
10. Cartão de Débito (`ttip in (2,3)`) — exige condição em `_PgtoDeb` e banco em `_BcoDeb`.
11. Cartão de Crédito com casamento exato de parcelas — condição em `_PgtoCred`, banco em `_BcoCred`.
12. Cartão de Crédito sem exigir parcela exata — mesmo filtro, fallback do passo 11.
13. **Quebra de Caixa** (`ttip==10 .and. tvr<0`): regra distinta — em vez de casar com `TLOJLANC`
    existente, **cria dois lançamentos artificiais** (`lndoc:="QB"`, `ltrans:=7`) diretamente, sem
    depender de contrapartida em aberto.
14. Consistência de vencimento com tolerância de 10 dias, genérica (sem filtro de tipo).
15. **Fallback absoluto**: "qualquer contas a receber em aberto", sem qualquer filtro de tipo/condição
    — garante que nada fique sem tentativa de casamento.

Após o cascateamento, `Gera_TlojMov(...)` grava o `TLOJMOV` definitivo (ver 1.5). Antes do
casamento, o sistema também remove pares de `ttip==2` com `tvr<0` junto com seu par positivo
correspondente — cancela um lançamento de cartão e sua reversão simultaneamente, deixando o carrinho
limpo (`caixa_lib.prg:13490-13577`).

**Mensagens literais relevantes de `Gera_Mov`**:
- `"Servico :" + tabela + "-" + chave + " nao consumiu creditos da conta no GC.^Favor contatar o
  Suporte."` — falha ao confirmar crédito no Gestor de Crédito (`caixa_lib.prg:13079`).
- `"Houve vinculacao de Servicos para a Nota Fiscal !"` (`caixa_lib.prg:13343`).

**Motor de casamento parcial** (`Function atualiza_mov`, `caixa_lib.prg:12525-12630`), usado dentro
de cada passe acima: compara saldo disponível (valor e encargos, separadamente) de `TLOJLANC` vs.
`TLOJTRCX` e aplica o menor dos dois — 4 casos (saldo do TLOJTRCX cobre tudo → marca `tlanc:=.t.`;
saldo do TLOJLANC é menor → aplica parcial e mantém o TLOJTRCX disponível; saldos cruzados → aplica o
menor de cada dimensão). Tolerância de até R$ 0,01 de diferença entre saldos foi adicionada como
correção do bug de pedidos VTEX (ticket `PRB0040649`).

### 1.5 Geração do lançamento contábil definitivo (`Function Gera_TLojMov`, `caixa_lib.prg:10143-11062`)

Recebe o array sumarizado de `TLOJTRCX` (via `GeraTrcxSum`) e casa cada linha de `TLOJ_L` (venda de
produto/serviço pendente de recebimento) com uma ou mais formas de pagamento, gravando os
lançamentos definitivos em `TLOJMOV`:

1. Tenta achar via `PosVlrTotal()` um único registro que cubra **exatamente** o valor total.
2. Se não achar, entra em **modo de rateio proporcional**: calcula um fator `nFator = saldo
   disponível do lançamento / saldo a distribuir`; se o fator excede 1, aplica só o saldo (máximo
   100%). Ajusta a última fração de encargos para eliminar diferença de arredondamento.
3. **Regra de "Quebra de Caixa"**: se sobra saldo não coberto e existe um lançamento `ttip==10`
   disponível, ativa modo quebra e refaz o laço considerando-o como fonte — **[INFERÊNCIA]**:
   mecanismo de tolerância para pequenas diferenças de caixa que não fecham exatamente com a soma
   das formas de pagamento.
4. Cada parcela é gravada com conta contábil fixa `112101` (contas a receber de cartão/financeira),
   valor líquido de taxa de cartão (`jtx := txcartao(banco, tabela, parcela, totalParcelas, data)`).
5. **Regra especial BNDES/SRM via TEFSITE**: se o usuário do lançamento é `"TEFSITE"` e a condição do
   pedido é `"DS"`, força `jndoc := "BNDES"` e `jtx := 0`; se `"SR"`, apenas `jtx := 0`.
6. Atualiza o `TCREC` original com o ID de transação gerado, com fallback progressivo de busca
   (chave de serviço → filial da NF → todas as filiais).

### 1.6 Geração de recebimento a lançar (`gera_rec`, `caixa_lib.prg:11344-11742`) e desmembramento (`Desm_Rec`, `caixa_lib.prg:12325-12524`)

`gera_rec` cria os registros `TLOJ_L` (linha "a receber" pendente) para produto, garantia ou
serviço/instalação, a partir da nota fiscal ou dos registros de `FRSERV`/`FRSERV_TMP`. **Serviço
tipo `"B"` (entrega/instalação) com valor R$ 0,01 é tratado como cortesia promocional e não entra no
lançamento.**

**Efeito colateral crítico de erro**: se `Desm_Rec` retorna falso para qualquer produto/serviço, a
rotina chama `lib_dev()` + `lib_ped(.f.)` + `close databases` + `My_Quit()` — **aborta o processo
inteiro e derruba a conexão/tela** em caso de inconsistência ao gravar `TLOJ_L`
(`caixa_lib.prg:11408-11412`, repetido ~6 vezes). **[INFERÊNCIA para a reimplementação]**: este
padrão de "abortar tudo" deveria virar uma exceção de negócio que reverte a transação de forma
controlada, não um encerramento abrupto de processo.

`Desm_Rec` grava/atualiza o `TLOJ_L`, distribuindo o valor total do produto/serviço entre as
condições de pagamento do pedido (podendo ser múltiplas, ex. parte cartão + parte dinheiro), via
`ObtemEncargosPgto`/`FormasPgtoPedido`. **Regra especial de tolerância para pedidos VTEX com condição
"ZZ"** (produto+serviço na mesma condição, ticket `PRB0040649`, régua `_PRB0040649_DIFZZ`): recalcula
a distribuição comparando o total da NF com o total das condições, corrigindo diferença de centavos
entre canais.

### 1.7 Desfazer o carrinho (`Lib_Dev`/`Lib_Ped`, `caixa_lib.prg:11743-12039`) e liberar NSU (`RemoveNSU`, `caixa_lib.prg:12052-12082`)

- `Lib_Dev`: desfaz o vínculo de um título de crédito (`TCREC`) que havia sido reservado para o caixa
  quando o lançamento não pôde ser concluído — libera `ruserbx`/`rinstr` para reuso em outro cupom.
- `Lib_Ped`: "cancelar tudo e recomeçar" — destrava pedidos, apaga `TLOJLANC`/`TLOJTRCX` do carrinho,
  **subtrai** de `TLOJTEF-TVRAPLIC` qualquer valor de cartão que havia sido parcialmente aplicado a
  este cupom (chamando `RemoveNSU`), e gera um novo `trcod`. É chamada após qualquer falha crítica no
  fechamento.
- `RemoveNSU`: quando `TVRAPLIC` chega a zero, limpa os campos de aplicação do `TLOJTEF`; para
  bancos específicos (`58` = Top Prêmio, `59`, `77`, `69`), quando o valor aplicado zera, o registro
  é efetivamente **apagado** (marcado `tcancel:=.t.` + `DbDelete`) — aparentemente restrito a NSUs
  gerados manualmente/sem integração real (o "NSU fictício" `"CARTAO  "` visto em `ValidaNSU`).

### 1.8 Devolução/crédito no fechamento (`Function Gera_TLojMov_Devolucao`, `caixa_lib.prg:15524-16786`)

Trata os lançamentos `TLOJTRCX` do tipo devolução/crédito (`ttip 9` = crédito em dinheiro,
`ttip 20` = crédito de lista/troco de Lista de Casamento), localizando o crédito original (`TCREC`
negativo) e dando baixa nele. **Não passa pelo casamento por condição de pagamento da seção 1.4** —
opera diretamente `TLOJTRCX → TCREC → TLOJMOV`.

Localiza a origem do crédito por três caminhos, conforme o campo composto `tterc`:
1. Serviço cancelado (`FRSERV` com `gstatus='C'`).
2. Crédito por **cancelamento de venda** (`ttp_car=="C"`) — busca em `FRSAID`.
3. Crédito de devolução comum — busca em `ERENT`/`FRSAID` com tipo de documento em `_notadevcredito`.

Em todos os três casos, se não achar na filial esperada, varre todas as filiais da empresa como
fallback (histórico de correção de bug de filial incorreta). **Regra "Troco de LC"**: se
`ttip==20` e `tnfd==0`, extrai o número/série da NF diretamente da string composta `tterc`
(ex.: `"1.63.LC.473590U9"`).

**Regra de "Depreciação"**: se há diferença entre o valor do crédito original e o valor efetivamente
aplicado (`tvrac>0`), gera um `TLOJMOV` extra na conta contábil `411290` com histórico
`"DEPRECIACAO REF.NF: "` + série da NF de origem — **[INFERÊNCIA]**: contabiliza a perda quando o
cliente usa menos crédito do que o disponível originalmente.

**Regra de auditoria de refaturamento** (ticket `RFS29433`): se o pedido de origem era um
refaturamento (`FCREFAT`), gera registro em `FLIBCRED` (log de liberação de crédito) e dispara
`Gera_Net_Mail_Liberacao_credito(.t.)` — envio de e-mail de auditoria quando um crédito de
refaturamento é liberado.

### 1.9 Fechamento de pedidos originados do site (`Function RecTefSite_Lanca`, `caixa_lib.prg:16787-17128`)

Fecha o caixa para pedidos vindos do site/TEF Site após a emissão da(s) NF(s): ajusta `TCREC` de
crédito de devolução para a filial do caixa físico, gera os registros de recebimento via `gera_rec`
para produto/garantia/instalação, chama `Gera_Mov`, e **finaliza marcando `TEFSITE->STATUS := "C"`**
(este é o ponto exato onde a fila de pendência de TEF-site sai do estado `"P"`).

**Regra recente para serviço sem vínculo** (ticket `PRB0040755`, régua `_SERV_TEF_SEMVINC`): serviço
com NF genérica `999999` não cria TEF automático — tratamento especial para "serviço sem vínculo"
introduzido no fluxo do Projeto Plataforma.

### 1.10 Apuração de cartões para VFP-e/MFE (`ApuraCartoes`/`Cartao_Deb_Pago`, `caixa_lib.prg:42932-43106`)

`ApuraCartoes` monta a lista de cartões (banco+NSU) usados no cupom para envio ao documento fiscal
eletrônico de venda fora do estabelecimento (VFP-e/MFE), excluindo explicitamente lançamentos de
"BONUS"/"SUB HAB". Se nenhum NSU for localizado, pergunta ao operador:
> `"Nao foi possivel localizar os NSU's deste documento fiscal^lancados no Caixa. (TLOJMOV)^ ^Se
> continuar nao sera enviado o VFP-e a Sefaz.^ ^^Deseja continuar mesmo assim?"` (`caixa_lib.prg:43041-43048`)

`Cartao_Deb_Pago` calcula quanto já foi pago em cartão de débito (parcela única, banco em `_BCODEB`)
e quanto em cartão de crédito na parcela específica solicitada (banco em `_BCOCRED`), com
diferenciação de cartões Fast Pay quando aplicável.

### 1.11 Observações transversais sobre o motor de lançamento

- **Dualidade Oracle/DBF**: praticamente todo acesso a `TLOJTRCX`/`TLOJTEF`/`TLOJLANC`/`TCREC` tem
  duas implementações paralelas (SQL via `IsTableOracle(...)`, migração `RFS36907`/2020, e navegação
  DBF nativa legada). **[INFERÊNCIA]**: para a reimplementação Java, apenas a lógica da versão
  Oracle é relevante.
- **Regra de arredondamento consistente**: ao dividir um valor por parcelas, a diferença de centavos
  é sempre jogada na **primeira parcela** — padrão repetido em `Gera_TLojMov`, `LancaTEF`,
  `LancNSU_tlojtrcx`.
- **Tolerância de R$ 10,00** em cheque (`vx1<=vx+10`) é distinta da **tolerância de 10 dias** em
  consistência de vencimento — unidades diferentes, mesma magnitude numérica, atenção ao portar.
- Tickets de bug recorrentes que sinalizam áreas historicamente frágeis: `PRB0040274` (arredondamento
  de caixa, 2024), `PRB0040649` (diferença de centavos em pedidos VTEX/App com produto+serviço
  condição "ZZ"), `PRB0040020` (monitoramento de TLOJMOV não gerado para Pix), `RFS13970` ("Troco de
  LC"), `RFS36237`/`RFS36835` (condições especiais BNDES/SRM).

(Fonte de toda a seção 1: agente de pesquisa dedicado, leitura direta de `caixa_lib.prg`, funções e
linhas citadas inline.)

---

## 2. Fechamento de caixa: conferência, sobra/falta e bloqueio por pendência de TEF

Fonte principal: `caixa_lib.prg`, funções `Confere_cx` (31665-33904), `Confere_cx_PendenciaTEF`
(34181-34288), `BloquearLancamentoCaixa` (34400-34418), `cx_aut` (5656-5671),
`EliminaDoCaixa_Transacao` (30863-31510), `EliminaDoCaixa_Devolucao` (31511-31622).

### 2.1 O que é conferido no fechamento (`Function Confere_cx`, `caixa_lib.prg:31665-33904`)

É a rotina central de conferência do caixa (usada tanto no fechamento real quanto em modo
consulta/"verificar pendência"). Para uma filial/caixa/data, varre **todos os documentos que
deveriam estar lançados no caixa** (notas fiscais de venda, notas de devolução, cupons fiscais/NFC-e/
SAT, serviços) e compara com os lançamentos efetivamente gravados em `TLOJMOV` e `TCREC`. Monta até
7 categorias de pendência e só libera o fechamento se **todas estiverem vazias**:

1. **Notas fiscais não lançadas no caixa / com diferença** (`aPendLanc`/`aPendDif`): soma o valor
   pendente de recebimento em `TCREC` e subtrai o que já está lançado em `TLOJMOV`; se sobrar
   diferença, tenta **autocorrigir** (gerar lançamento faltante, ajustar `TLOJMOV`, baixar `TCREC`
   como devolvida/cancelada) e só cai em pendência real se nenhuma regra de autocorreção se aplica.
2. **Serviços (`FRSERV`)** com valor relevante (`gvrserv > 0.02`) também entram na malha de
   comparação.
3. **Reconciliação por transação**: agrupa lançamentos por chave (empresa+filial+NF+série+...) e
   compara a soma com o valor da nota em `FRSAID`; diferença gera pendência rotulada **"NF COM DIF
   CAIXA"**.
4. **Cupons fiscais em aberto** (`aPendCup`): cupons emitidos nos últimos 3 dias sem série de
   impressora fiscal preenchida (não impressos/vinculados).
5. **Notas NFC-e/SAT com processo em aberto** (`aPendNFCe_SAT`): status de autorização/cancelamento
   ainda pendente (`'0'`, `'2'` ou vazio).
6. **Pendência de TEF** (`aPendTEF`): delega para `Confere_cx_PendenciaTEF` — ver 2.2.
7. **Inconsistência de devolução**: soma todos os lançamentos de transação de devolução (`jtrans=9`)
   da chave do caixa; se o total não fecha em zero, é sinalizado.

Além disso, se a filial usa PAF-ECF, chama `VerificaPreFechamento()`, que verifica se o operador
executou a opção "Pré-Fechamento" no Fast PAF e se existem registros PAF pendentes de processamento
vinculados a DAVs/serviços.

**Regra de decisão** (`caixa_lib.prg:33837`):
```
if Len(aPendLanc) > 0 .or. nSomaLancDev<>0 .or. Len(aPendDif)>0 .or.
   Len(aPendCup)>0 .or. Len(aPendPaf)>0 .or. Len(aPendTEF)>0 .or. Len(aPendNFCe_SAT)>0
   // exibe as 7 telas de pendência; fechamento NÃO liberado
else
   lRetorno := lPAFOK   // fechamento liberado, condicionado ao pré-fechamento PAF quando aplicável
endif
```

**Não existe, nesta função, nenhum conceito de "sobra" ou "falta" de dinheiro físico em caixa**
(nenhuma ocorrência de `SOBRA`/`FALTA` foi encontrada no arquivo inteiro). A conferência aqui é
**documental** (nota fiscal × lançamento × TEF), não uma contagem física de numerário.
**[INFERÊNCIA]**: se existir uma etapa de contagem física com tolerância de sobra/falta, ela está em
outro módulo não coberto por este levantamento — recomenda-se investigação adicional antes de
assumir que essa regra não existe no GAN.

### 2.2 Bloqueio de fechamento por pendência de TEF (`Function Confere_cx_PendenciaTEF`, `caixa_lib.prg:34181-34288`)

É a função que efetivamente determina se existe TEF pendente de aplicação/baixa, comparando o valor
autorizado (`TVR`) com o valor já aplicado a documentos (`TVRAPLIC`) em `TLOJTEF`:

1. Seleciona registros de `TLOJTEF` da empresa/filial/caixa com `tcancel != 1`, `tbaix != 1` e
   `tdtdoc >= dDataImpl` (data de implantação do "Projeto Fundação").
2. **Auto-baixa de "documentos-curinga"**: se o documento é `C9999999`/`C0000000` (lançamentos
   manuais de TEF não identificado) ou a bandeira está na régua `_TLOJTEFBAIXACX`, o sistema **baixa
   automaticamente** (`tbaix:=.t.`); se a bandeira também está em `_TLOJTEFBXCANCE`, marca como
   cancelado. Comentários do autor citam tickets `PRB0040295` ("Erro de tradeup no fechamento de
   caixa") e `PRB0040792` ("Ajuste da baixa automatica dos TEFs no caixa") — correções pontuais para
   não travar o fechamento indevidamente.
3. **Condição central de possível pendência**: TEF não cancelado, não baixado, diferente dos
   documentos-curinga, com `(TVR - TVRAPLIC) > 0.10`.
4. **Antes de considerar pendente de fato, reaplica o valor**: consulta `TLOJMOV` por
   cliente+documento+bandeira e recalcula `TVRAPLIC` a partir da soma real dos lançamentos (`UPDATE
   TLOJTEF SET TNFAPLIC=..., TVRAPLIC=...`) — comentário do autor: "Verfica se o TEF está aplicado
   totalmente no caixa" (2022-03-12).
5. **Condição de bloqueio final, após a reconciliação**: `(TVR - lnTotTefRecalculado) > 0.10` →
   entra na lista `aPendTEF`.

> **Regra de bloqueio consolidada**: o fechamento de caixa é bloqueado quando existe ao menos um
> documento TEF ativo (não cancelado), ainda não baixado, diferente dos documentos-curinga
> `C9999999`/`C0000000`, cuja diferença entre o valor autorizado na maquininha e o valor efetivamente
> aplicado a lançamentos de nota fiscal no caixa (recalculado a partir de `TLOJMOV`) seja **superior a
> R$ 0,10**.

A tela de exibição ao operador usa o rótulo **"DOCUMENTOS TEF EM ABERTO"**. Cada item pendente exibe
bandeira, número do documento (NSU), data, quantidade de parcelas, usuário TEF, cliente, valor
autorizado e valor aplicado.

### 2.3 Quem pode fechar / acessar o caixa (`Function cx_aut`, `caixa_lib.prg:5656-5671`)

O usuário precisa estar cadastrado na tabela `TLOJAUT` para aquela empresa+filial+número de caixa,
**a menos que** a variável global `master` seja verdadeira (usuário administrador, dispensa a
checagem). Mensagem de bloqueio: `"Voce nao esta'autorizado a acessar este caixa, nesta
Empresa/Filial..."`. **[INFERÊNCIA]**: `master` é definido em outro módulo de login/segurança, fora
do escopo lido. Não há checagem de perfil/senha de supervisor **dentro** de `Confere_cx` — a
autorização é sobre acessar o caixa, não sobre autorizar diferenças no fechamento.

### 2.4 Exceção de fechamento em ambiente de Treinamento

```
// caixa_lib.prg:33893-33897
If !lRetorno .And. AreaSistema("treinamento") .And. MyAt( sen_nome, regua("_FECHACX_COM_PEND") ) > 0
   If sn("TREINAMENTO: Deseja fechar o caixa mesmo com PENDENCIA ?")
      lRetorno := .T.
   EndIf
EndIf
```
Somente na área de treinamento, e apenas para usuários listados na régua `_FECHACX_COM_PEND`, é
permitido forçar o fechamento mesmo com pendência, mediante confirmação interativa. **Em produção
este desvio não existe.**

### 2.5 Exceção fiscal para caixas automáticos — feature aparentemente incompleta

Bloco de funções estáticas recém-adicionadas (`caixa_lib.prg:31625-31663`), com comentário do autor:
> "Regra de excecao fiscal: Permite fechamento somente para filial 00 e caixas 95, 96, 97, 98 e 99
> quando houver NFC-e/cupom com status rejeitada ou aguardando retorno. Para qualquer outra
> combinacao, o bloqueio original permanece inalterado."

```
Static Function PermiteFechamentoCxExcecaoFiscal( cFilial, nCaixa )
Return ( cFilial == "00" .and. AScan( { 95, 96, 97, 98, 99 }, nCaixa ) > 0 )

Static Function DeveIgnorarPendenciaFiscalFechamento( cFilial, nCaixa, cStatus, cStatCanc )
Return ( PermiteFechamentoCxExcecaoFiscal(...) .and. EhPendenciaFiscalBloqueante(...) )
```

**Ponto de atenção**: não foram encontradas chamadas a `DeveIgnorarPendenciaFiscalFechamento` em
nenhum outro ponto do arquivo — a regra documentada em comentário **não está (ainda) conectada** à
checagem real de `aPendNFCe_SAT`. Pode ser feature incompleta, código morto, ou chamada de um módulo
fora do escopo lido. **Recomenda-se confirmar com o time de negócio antes de portar esta exceção para
Java** — o comportamento ativo do sistema pode não corresponder ao comentário.

### 2.6 Bloqueio de novos lançamentos em caixa aberto em data retroativa (`BloquearLancamentoCaixa`, `caixa_lib.prg:34400-34418`)

Distinto do bloqueio de *fechamento* (seção 2.2): este bloqueia **novos lançamentos** quando o caixa
está aberto em uma data diferente de hoje:
```
If dDtCx<Date() .and. Left(regua("_BLOQCAIXADT_RETRO",.f.),3)=="SIM"
   ... tlojsdo->ldesb_fech ...
   If tlojsdo->( !EOF() ) .and. !tlojsdo->ldesb_fech
      MyAlert("Seu caixa esta aberto em data diferente de hoje!^ ^"+
              "Para continuar utilizando esta opcao devera efetuar^"+
              "o fechamento caixa dos dias anteriores.","Bloqueio")
      lReturn := .t.
   EndIf
EndIf
```
Controlado pela régua **`_BLOQCAIXADT_RETRO`** (já identificada no modelo de dados) e pela flag
`TLOJSDO->ldesb_fech` ("desbloqueado para fechamento" — liberação manual, provavelmente por
supervisão/rotina de desbloqueio; ver seção "Lacunas" quanto a `desbloqfechamcaixa.prg`, que
provavelmente é quem seta essa flag).

### 2.7 Tolerância documental de R$ 0,10

Tanto `Confere_cx` (via `myround(...,2)<>0` combinado a ajustes automáticos de centavos) quanto,
explicitamente, `Confere_cx_PendenciaTEF` (`(TVR-TVRAPLIC) > 0.10`) usam **R$ 0,10** como limiar de
diferença aceitável antes de considerar algo uma pendência real — mas apenas após a tentativa de
autocorreção automática (ver 2.1 e 2.2), não como uma "tolerância de sobra/falta" livre.

### 2.8 Estorno/eliminação de lançamentos já gravados no caixa

**`Function EliminaDoCaixa_Transacao`** (`caixa_lib.prg:30863-31510`): estorna (remove) do caixa um
conjunto de lançamentos identificados por lista de IDs de transação, tipicamente ao cancelar uma
venda/serviço antes do fechamento:
- Se o valor do lançamento é negativo (devolução/crédito), localiza o título em `TCREC` e, se
  pertence a nota de devolução/crédito ou serviço de devolução, **limpa os campos de baixa**
  devolvendo o título ao estado "em aberto"; se ligado à Lista de Casamento, atualiza os créditos
  disponíveis no site (`atu_tsitecred`).
- Se o valor é positivo (venda), o lançamento entra em lista para reestorno via chamada recursiva a
  `EliminaDoCaixa` (evita remover só parte de uma NF composta).
- Ao final, libera cancelamentos de serviço pendentes de "chave de cancelamento" e **exclui o
  registro de `TLOJMOV`**.
- Mensagens: `"Como se trata de uma documento pago com devolucao serao ^estornados os seguintes
  documentos lancados na mesma transacao:^"` ou `"Documentos estornados lancados na transacao:^"`.

**`Function EliminaDoCaixa_Devolucao`** (`caixa_lib.prg:31511-31622`): variante usada quando o
`TLOJMOV` corrente **é ele próprio** uma devolução — confirma interativamente:
> `"Achei Devolucao [emp.fil.nf.serie] no valor de: [valor] Elimino [s/n]:"`

Se confirmado, delega para `EliminaDoCaixa_Transacao` (se pertence a uma transação) ou trata
diretamente o `TCREC`/`FRSERV`/`TLOJMOV` correspondente. Comentário do autor: "Obs: Deve estar com o
tlojmov posicionado" — pré-condição implícita e frágil (depende do cursor de banco já estar no
registro correto), risco de acoplamento a corrigir na reimplementação (deveria virar parâmetro
explícito).

### 2.9 Observações transversais sobre fechamento de caixa

1. Existe um **mecanismo extensivo de autocorreção silenciosa** antes de qualquer pendência ser
   exibida ao usuário (regeneração de `TLOJMOV`, baixa automática de `TCREC`, rebaixa de `TLOJTEF`).
   A "regra de bloqueio" não é uma comparação estática simples — é o resultado de um processo de
   **reconciliação em duas fases**: tentar corrigir automaticamente, só então bloquear se não
   corrigiu.
2. Comentários de autores (`PRB0040252` — "Ajustes de pendencia de caixa", `PRB0040295`,
   `PRB0040792`, `PRB0040848` — "Ajuste de lançamento duplicado no caixa virtual") evidenciam que a
   lógica de conferência de caixa é **alvo frequente de patches corretivos pontuais em produção** —
   reforça a necessidade de testes de regressão abrangentes ao portar essas regras.
3. **`caixa.prg` (tela/menu principal do caixa) NÃO implementa o fechamento de caixa diretamente.**
   O menu principal de `Main()` (`caixa.prg:2405-2412`) oferece apenas: Movimentações, Transações
   Complementares, Correios, Operações TEF, Processos, Faturamento Antecipado, Imprimir Relatório e
   Reimpressão de Cupom — **não há opção "Fechar Caixa" nesse menu**. As opções "Processos"
   (`Menu_Processos()`, chamada em `caixa.prg:10008`) e "Operações TEF" (`OperacaoDiretasTEF()`,
   chamada em `caixa.prg:10005`) delegam para funções **externas**, não encontradas em nenhum `.prg`
   do diretório `gan2` pesquisado até agora. **[INFERÊNCIA]**: a UI de fechamento provavelmente
   chama `Confere_cx`/`Confere_cx_PendenciaTEF` (esta seção) a partir de um módulo fora do escopo
   atual — os achados desta seção 2 devem ser tratados como a fonte primária de regras de fechamento,
   não `caixa.prg`. (Achado direto em `caixa.prg:2405-2412`, `10005`, `10008`.)

(Fonte da seção 2: agentes de pesquisa dedicados, leitura direta de `caixa_lib.prg` e `caixa.prg`,
funções e linhas citadas inline.)

---

## 3. Integrações TEF-site, FI (Financeiro Integrado) e voucher/crédito

Fonte principal: `caixa_lib.prg`, funções `ver_vraplic` (4948-5057), `EMultiTefSite` (30606-30641),
`SelecionePedidoPagFI` (30643-30660), `PegaCodigoPatrocinador` (30661-30683),
`AtualizaNotaDebitoFI` (30684-30690), `AtualizaFiStatusPag` (30693-30761), `AtualizaFictrl_ped` e
vizinhas (30766-31510), `procTefSite_AF` (34422-35134), `FI_Atualiza_TEFSITE` (35154-35213),
`ValidarClienteTefSite` (44674-44698), `ValidaCreditoBloqueadoIndevido` (22831-22914),
`ConsultaPedidoCaixa` (40455-41041), `ProcTefSiteLog` (45036-45067), `Verifica_TEF` (45195-45209),
`ValidaPosFastP` (45298-45371), `ClickUltraSemPackLiberado` (45531-45551),
`RelancaTlojmov3PePix` (45654-45801, **desativado**), `VoucherBuyBack` (38350-38508),
`BaixarVoucher` (38510-38558), `ValidaCredito_SegQuebra` (42280-42309), `MenuPOSA`/`AnularPosa`
(41514-42239), `verpendcx` (5675-5689).

### 3.1 Diferenças estruturais entre TEF de site e TEF físico de loja

- **TEFs de site multi-forma** são controlados por uma tabela adicional, `FCPG_SITE` (até 4 slots
  meio/valor), inexistente para TEF físico de loja — `SelecionePedidoPagFI` e `AtualizaFiStatusPag`
  só existem porque o pagamento pode ser fracionado no e-commerce em até 4 formas.
- **Meios de pagamento de site são identificados por código numérico** (`meiopgto`, ex. `"5108"`,
  `"5109"`, `"5118"` para Pix) checado literalmente no código, e por flags de conteúdo (`giftcard`,
  `pedvtex`) — não há granularidade equivalente para TEF físico, que se baseia em `TBCO`/`TNDOC`
  (banco + número do documento do POS).
- **Reconciliação pedido-site × pedido-físico** passa por múltiplas pontes: `ObtemPedidoGanVTEX()`
  (VTEX→GAN), `PegaCodigoPatrocinador`/`FICTRL_PED` (programas de incentivo "Fast Incentivos"),
  `AtualizaFictrl_ped`/`AtualizaRemessaFi` (grava NF de venda/remessa de volta no controle FI do
  pedido site), e `ValidarClienteTefSite` (garante que o cliente seja o mesmo em `FCARPED`,
  `TERRALIB` e `TEFSITE`).
- **Pedidos VTEX recebem tratamento de status diferenciado**: em `AtualizaTerralibServAVSite`, o
  campo `tstatus` só é atualizado via `LogPedSiteStatus` para pedidos **não-VTEX**; pedidos VTEX
  pulam essa atualização.
- O **status do TEFSITE** (`'P'` pendente, `'*'` processado, `'C'` confirmado) governa quais
  registros entram em cada etapa de conciliação: `EMultiTefSite` só lê `'P'`/`'*'`;
  `RelancaTlojmov3PePix` (quando ativa) só lê `status='C'`.

### 3.2 Conciliação multi-forma de pagamento do site (FI)

`EMultiTefSite` (`caixa_lib.prg:30606-30641`) verifica se um pedido de site tem múltiplas formas de
pagamento e monta as listas de recnos de `TEFSITE` a conciliar, classificando em 3 buckets: (1)
Voucher Givex Fast Incentivos (`pedvtex` não vazio + `meiopgto=="5109"`); (2) Gift de Crédito de
Lista antiga (`giftcard` não vazio ou `pedvtex`+`meiopgto=="5108"`); (3) demais meios validados por
`EhCondSiteLeJour`. Comentário do autor: **"Nao mudar o status apenas dos registros processados"**.

`AtualizaFiStatusPag` (`caixa_lib.prg:30693-30761`) confirma se todos os TEFs de um pedido FI batem
exatamente com o cadastrado em `FCPG_SITE`: para cada TEF, tenta casar sequencialmente contra os 4
pares meio/valor do pedido; se casar com qualquer um, passa ao próximo; se nenhum casar,
`lOk:=.F.`. Só retorna verdadeiro se **todos** os TEFs do pedido casaram corretamente — é a lógica
central de conciliação entre pedido-site (FI/multi-forma) e TEFs físicos registrados.

### 3.3 Emissão de NF a partir da fila TEFSITE (`Function procTefSite_AF`, `caixa_lib.prg:34422-35134`)

**[INFERÊNCIA sobre o significado de "AF"]**: não definido em comentário; o único ponto de chamada
externo (`ganlib4.prg:17643`, fluxo de Lista de Casamento) e o assunto do e-mail gerado
(`"EMISSAO DE NF POR CONF.TEFSITE - (AF)"`) sugerem que é uma variante especializada de `procTefSite`
para gerar/ajustar Nota Fiscal (VF/MF) de reposição vinculada a item de Lista de Casamento —
possivelmente "Ajuste de Fatura". Recomenda-se confirmar com o time de negócio antes de nomear a
funcionalidade equivalente em Java.

Varre a fila `tefsite` (status `"P"`) de pedidos de Lista de Casamento e, para cada registro, valida
uma extensa cadeia de consistência antes de emitir a NF:

- `"Falta de informacao no arquivo do site."` — campos obrigatórios ausentes.
- `"Bandeira do Cartao nao encontrada na regua _BcoCred."`
- `"Pedidos na condicao 00/CL/LJ com divergencia de valores:"` — valor do pedido não bate com o
  valor pago (os comentários mostram a lista de condições aceitas evoluindo ao longo do tempo:
  `00` → `00/CL` → `00/CL/LJ`).
- `"Pedido :... Vr Pedido nao bate com Vr itens Ped: ..."` — soma de itens não bate com o total do
  pedido.
- `"Pedido :... sem tranportadora informada."` / `"Tranpostadora nao cadastrada: "` (erros de
  digitação preservados do código-fonte original).
- `"Nao encontrei o cadastro do cliente do pedido."` / `"...do endereco do cliente do pedido."`
- `"O codigo do cliente nao confere com o codigo do cad. de enderecos."`
- `"CEP do local de entrega (scadgere) nao localizado na base DNE do pedido."`
- Regras específicas de Lista de Casamento: `"Nao encontrei a Lista de Casamento(...) desta
  venda."`, `"...do cliente do noivo/noiva da lista..."`.
- `"Faturamento interestadual bloqueado: "`
- `"Todos os produtos do pedido pai ... e filhos devem estar packeados"`
- `"Condicao de pagamento do pedido inconsistente com a fatura."`
- `"Pedido Site: [pedsite] nao encontrado para confirmacao de pagamento"`

Se todas as validações passam, emite a NF (VF ou definitiva, conforme regras de venda futura),
notifica por e-mail (assunto `"EMISSAO DE NF POR CONF.TEFSITE - (AF)"`), e registra o vínculo via
`RecTefSite_Lanca`.

**Tratamento de erro**: em caso de erro, o registro **não muda de status** — permanece `"P"`
(pendente), apenas grava o motivo em `obs`. Isso significa que **volta a ser reprocessado na
próxima execução do job** até a causa raiz (dados do pedido/cliente/endereço) ser corrigida
manualmente. Diferente da pendência de TEF físico (seção 2.2), esta fila **não bloqueia diretamente
o fechamento de caixa da loja física** — é uma fila de processamento de e-commerce em lote.

`FI_Atualiza_TEFSITE` (`caixa_lib.prg:35154-35213`) marca registros de `TEFSITE` como pertencentes
ao programa **"Fast Incentivos"** (`FASTINC:=.t.`), e funciona como **filtro de exclusão** dentro do
laço de `procTefSite_AF`: registros de Fast Incentivos são **pulados** do processamento normal de
emissão de NF por TEF do site, evitando faturamento indevido/duplicado.

### 3.4 Validação de titularidade do cliente entre site e loja (`ValidarClienteTefSite`, `caixa_lib.prg:44674-44698`)

Valida se o cliente do pedido (`FCARPED`), do pedido do site (`TERRALIB`) e do TEF do site
(`TEFSITE`) são todos o mesmo — controlada pela régua `_VLDCLIFAT` (se não contém `"SIM"`, não
valida nada). Mensagens:
- `" Cliente do Pedido (FCARPED) diferente do Pedido Site (TERRALIB) (FCARPED=..., TERRALIB=...)  "`
- `" Cliente do Pedido (FCARPED) diferente do TEFSITE (FCARPED=..., TEFSITE=...)  "`

Comentário de mudança de regra (`IN91446355`, 2022-09-14): a condição `.and. !Empty(ClienteSite)`
foi removida nessa correção — a validação passou a disparar sempre que os códigos diferem (ficou
mais estrita), não apenas quando o campo estava preenchido.

### 3.5 Liberação de crédito bloqueado (`ValidaCreditoBloqueadoIndevido`, `caixa_lib.prg:22831-22914`)

Analisa um `TCREC` bloqueado com `RUSERBX == "BLOQ.CAIXA"` ou `"BLOQ.PAFCL"` e decide se deve ser
liberado. Três condições alternativas de liberação:
1. Bloqueio originado por pedido do site (`RINSTR` começa com `"SITE CL:"`): se o pedido não está
   mais "Pendente" no `TERRALIB`, libera.
2. **Bloqueio expira automaticamente após 1 dia** (`Date() > Stod(SubStr(rinstr,3,8))`).
3. Se ainda não foi lançado, a filial bate e o usuário atual é quem bloqueou, libera — **exceto** se
   o usuário for `"INTEGRATOR"` (a menos que o bloqueio seja `BLOQ.PAFCL`) — comentário: "Nao liberar
   credito ja utilizado pelo PAF".

Antes de liberar, revalida se o crédito já não foi utilizado (busca em `TLOJMOV`/`ATLOJMOV`) — só
limpa o bloqueio se não achar uso.

### 3.6 Programa Fast Pay (cashback por bandeira/tipo de cartão) — `ValidaPosFastP`, `caixa_lib.prg:45298-45371`

Valida se os pagamentos com cartão lançados no POS correspondem corretamente às condições de
pagamento "Fast Pay" (benefício por bandeira/tipo de cartão Black/Platinum, ticket `DMND0001476`):
identifica o BIN do cartão via `EhCPFastPay()` e mapeia BIN → tipo via régua `_CASHBACK_TP_CARTAO`.
Valida que cada linha de venda marcada como Fast Pay tem correspondência exata em quantidade de
parcelas, valor e tipo de cartão entre os TEFs realmente lançados. **[INFERÊNCIA sobre a natureza
exata do "Fast Pay" como benefício — mecânica de validação confirmada, mas semântica de negócio do
benefício em si não detalhada no trecho lido]**.

### 3.7 Liberação de retirada sem pack (Click & Collect / Ultra FAST) — `ClickUltraSemPackLiberado`, `caixa_lib.prg:45531-45551`

Lê o campo texto livre `TEFSITE->obs` e faz **parsing posicional de string** para determinar
liberação: considera liberado se `Left(obs,31)=="Itens do Pedido ClickAndCollect"` e
`Substr(obs,54,8)=="LIBERADO"`, ou o equivalente para "Ultra FAST". Exemplo real do texto:
`"Itens do Pedido ClickAndCollect: 84-1468872 sem pack LIBERADO AAAAAAAAAA"`. **[Risco identificado
para a reimplementação]**: o campo `obs` é preenchido por outro processo com texto semiestruturado, e
esta função faz parsing posicional frágil — deveria virar um campo estruturado/enum em Java.

### 3.8 Voucher de Buyback/Troca (`VoucherBuyBack`/`BaixarVoucher`, `caixa_lib.prg:38350-38558`)

Gerencia o "Vale Bônus"/Buyback (troca de aparelho usado por crédito) via integração com parceiros
externos — **dois integradores coexistem**, escolhidos pela régua `_OPERATIVATROCAFAST`: `"1"` =
Trocafone, `"2"` = Allied. Ações: `"D"` (digitação/consulta), `"B"` (baixa/consumo), `"C"` (consulta
de campo do resultado).

- Mensagem se o operador não digitar o número: `"informe o numero do Vale Bonus !!"`.
- Falha de comunicação com Trocafone: `"Falha de comunicacao entre Fast Shop e a Trocafone^Erro
  interno: [msg]"` ou `"...Erro indeterminado"`.
- Critério de sucesso Trocafone: `STATUS_MSG` em `{"SERVICE SUCCESSFULLY","NOT FOUND","SUCESSO"}` **e**
  `DISPONIVEL=="SIM"`. Critério de sucesso Allied: `STATUS_MSG=="SUCESSO"` **e**
  `STATUSSAV=="PENDENTE"` **e** `DISPONIVEL=="SIM"`.

`BaixarVoucher` grava em `FTABBUYBACK` o resultado da operação, vinculando eventualmente o voucher à
NF finalmente emitida (`UPDATE ftabbuyback SET dtemissao=..., nf=..., serie=..., valornf=... WHERE
voucher=?`).

### 3.9 Cartão POSA (seguro vendido no caixa) — `MenuPOSA`/`AnularPosa`, `caixa_lib.prg:41514-42239`

Cartão POSA é vendido como um **seguro**, associado a um título a pagar à seguradora. Regras:
- **Cancelamento só permitido até 30 dias** após o vencimento de garantia (`gdtvengar < date()-30` →
  bloqueia com `"Fora do prazo para efetuar o cancelamento do cartao POSA."`).
- Controle de permissão via régua `_CANC_POSA_ATIVADO` (usuários autorizados a cancelar cartão já
  ativado pelo cliente); sem permissão: `"Usuario sem direito de cancelar POSA Ativado"`.
- Lojas com **Fast PAF** não reimprimem comprovante POSA pelo GAN: `"Desabilitada a reimpressao de
  servico.^ Esta loja utiliza o aplicativo Fast PAF !!!"`.
- **Anulação** (diferente de cancelamento — estorno completo): só permitida se não está lançado no
  caixa, tem contas a receber vinculado e não foi pago. Mensagens: `"Contas a Receber nao encontrado
  ou ja Baixado!"`, `"Titulo ja' pago a Seguradora, nao posso anular..."`.
  Tela de confirmação: `"O processo de ANULACAO, nao podera' ser estornado, caso voce nao
  tenha^CERTEZA, consulte o DEPTO.FINANCEIRO."` + aviso piscante para anexar cópia do recibo de
  cancelamento.
  Gera par de lançamentos em `TLOJMOV` (saída + entrada, `jtrans:=10`, mesma transação) — padrão de
  estorno em caixa por contrapartida dupla.

### 3.10 Crédito de Seguro Quebra (`ValidaCredito_SegQuebra`, `caixa_lib.prg:42280-42309`)

Valida se o cliente pode usar crédito de "Seguro Quebra" (garantia estendida/quebra acidental)
vinculado a um serviço:
1. **Regra de prazo**: permitido se `Date() - GDTVENGAR <= regua("_LIM_DIAS_CRED_GQ")` (dias desde o
   vencimento da garantia, limite configurável).
2. **Exceção por mesmo tipo de serviço** (avaliada só se a regra 1 falhou): permite usar o crédito
   **independente do prazo** se a série de devolução corresponde exatamente ao mesmo tipo de serviço
   original (`"DS"`↔`gserv=="S"`, `"DQ"`↔`gserv=="Q"`, `"DA"`↔`gserv=="V"` — **atenção**: a série
   `"DA"` é comparada a `gserv=="V"`, não `"A"`, possível pista de nomenclatura não óbvia que merece
   confirmação com o time de negócio). Comentário do autor: "Permitido utilizar credito de devolução
   quando for para o mesmo serviço, independente da data."

### 3.11 Reprocessamento de TEF de site (`Verifica_TEF`, `caixa_lib.prg:45195-45209`) e log de diagnóstico (`ProcTefSiteLog`, `caixa_lib.prg:45036-45067`)

`Verifica_TEF` recalcula/corrige `TLOJTEF->TVRAPLIC` para cliente/TEF/banco específico, comparando
valores como string formatada (`Str(x,16,2)`) para evitar diferenças de ponto flutuante — mesma
prática vista em `ver_vraplic` (item 1.5), mas sem considerar `TLOJTRCX` nem "cliente presente".

`ProcTefSiteLog` é logging condicional (só ativo com régua `_PROCTEFSITELOG="TRUE"`) criado
especificamente para rastrear duplicidade de TEF de site (ticket `PR32536 - "TZ Duplicadas"`) —
evidencia que duplicidade de NF/TEF de site foi um problema conhecido o suficiente para justificar
instrumentação dedicada.

### 3.12 Função desativada: relançamento de Pix/3P (`RelancaTlojmov3PePix`, `caixa_lib.prg:45654-45801`)

**Todo o corpo da função está comentado no código-fonte** (bloco `/* ... */`) — existe no arquivo mas
**não está ativa em produção**. Ticket associado: `PRB0040846` ("Ajuste para relancar as notas de
Pix ou 3P no caixa e recriar o tlojmov", 2025-12-04). Quando ativa (regra documentada, não executada):
reprocessaria vendas pagas via Pix/3P cujo `TLOJMOV` não foi gerado corretamente, reaproveitando ou
gerando nova transação de caixa. **[INFERÊNCIA]**: referência histórica de uma correção pontual
aplicada manualmente uma vez e depois desligada — não deve ser portada como regra ativa sem
confirmação do time de negócio.

(Fonte da seção 3: agente de pesquisa dedicado, leitura direta de `caixa_lib.prg`, funções e linhas
citadas inline.)

---

## 4. Lançamento de formas de pagamento adicionais na tela do caixa (`caixa.prg`)

Complementa a seção 1 (que cobre o motor genérico em `caixa_lib.prg`): esta seção documenta as
procedures de tela em `caixa.prg` que capturam formas de pagamento específicas e gravam
diretamente em `TLOJTRCX`. Padrão estrutural comum a quase todas (documentado uma vez): (a) somam
lançamentos já existentes do mesmo `ttip` na transação corrente (`trcod`), consolidando em um
único registro; (b) pedem um valor ao operador; (c) em `ESC` sobre um registro existente,
perguntam confirmação (`sn()`) antes de excluir; (d) cada uma tem uma variante SQL Oracle e uma
variante DBF legada em paralelo (herança da migração `RFS36907`, vários autores/SPs) — mesma
regra de negócio nos dois caminhos, exceto onde indicado.

| ttip | Forma | tbco | ttrans | tdoc fixo | Função/fonte |
|---|---|---|---|---|---|
| 5 (leitura) / 7 (gravação) | Financeira | 74 (se `cTbl1` em `_keyctlm`) ou 73 | 5 | nº contrato "F..." | `LancaFinanceira` (caixa.prg:11674-12042) / `CredSimpl` (caixa.prg:1314-1631, grava `ttip=7`) |
| 6 | Bônus (subsídio/buyback/manual) | 65 subsídio / 76 comp. tributos / régua `_BUYBACK_BANCO` | 2 | "BONUS" / "BONUS BB" | `LancaBonus` (caixa.prg:13342-13739) |
| 8 | Boleto | 0 | 7 | "BOLETO" | `LancaBoleto` (caixa.prg:11584-11673) |
| 10 | Quebra de Caixa | 84 | 7 | "QB" | `LancaQuebraCaixa` (caixa.prg:12043-12136) |
| 11 | Consórcio BB | 79 | 2 | "CONS.BB" | `LancaConsorcioBB` (caixa.prg:12137-12222) |
| 12 | BMG | 80 | 2 | "BMG" | `LancaBMG` (caixa.prg:924-1002) |
| 13 | Match Point | 81 | 2 | "MATCH POINT" | `LancaMatchPoint` (caixa.prg:832-922) |
| 14 | Leasing | 82 | 2 | (nº contrato digitado) | `LancaLeasing` (caixa.prg:1005-1089) |
| 15 | TP (Transação Pendente) | 83 | 2 | "TR.PEND.TP" | `LancaTP` (caixa.prg:686-774) |
| 16 | Cobrança Escritural | 1 | 7 | "COBR.ESCRIT." | `LancaCobrancaEscritural` (caixa.prg:574-682) |
| 17 | GMP2 | 85 | 2 | "GMP2" | `LancaGMP2` (caixa.prg:49-130) |
| 18 | Cartão BNDES | 30 | 2 | "BNDES" | `LancaCartaoBNDES` (caixa.prg:12223-12308) |
| 20 | Troco em LC (crédito loja) | 1 | 0 | "TROCO LC" | `LancaTrocoLC` (caixa.prg:12309-12403) |
| 21 | Concessão de Crédito | régua `_BCO_CONC_CREDITO` | 21 | "CONS.CR." | `LancaConcessaoCredito` (caixa.prg:12406-12469) |

### 4.1 Regras de teto de valor (heterogêneas entre funções)

Nem todas as formas têm o mesmo teto de validação — achado relevante para a reescrita:
- **Com teto `valor ≤ saldo do pedido`** (`v>0 .and. v<=vtot-t`): GMP2, Boleto, BMG, Leasing.
- **Sem teto ativo** (só `v>0`, ou teto comentado/desativado no código): Cobrança Escritural, TP,
  Match Point, Consórcio BB, Cartão BNDES, Troco LC, Concessão de Crédito.
- **Tolerância de R$10,00 acima do saldo**: `LancaFinanceira` (`vx1<=vx+10`, caixa.prg:11781).
- **Teto fixo de R$1,00 positivo**: `LancaQuebraCaixa` (`v<=1 .and. v>0`, caixa.prg:12109) —
  regra atual; uma versão anterior (comentada no código, autor Bruno Pereira, 08/10/2012 e
  04/02/2013) permitia valores negativos fora da filial do Rio, depois revista.

**[INFERÊNCIA]** — a ausência de teto em Cobrança Escritural/TP/Match Point/Consórcio
BB/BNDES/Troco LC/Concessão de Crédito pode ser proposital (formas com saldo pré-calculado por
outra rotina, ver 4.2) ou uma inconsistência não intencional; recomenda-se confirmar com o time de
negócio antes de decidir se a reescrita deve impor um teto uniforme.

### 4.2 Formas com saldo pré-calculado obrigatório

`LancaTP`, `LancaMatchPoint` e `LancaConsorcioBB`/`LancaCartaoBNDES` só abrem a tela de digitação
se uma variável pública (`v_TP`, `vMatchPoint`, `vConsorBB`, `vCartaoBNDES`) já tiver sido
calculada por outra rotina fora do escopo lido; caso contrário bloqueiam imediatamente com
**"Nao temos valores para lancar nesta condicao"** (caixa.prg:692, 838, 12217, 12303).
`ValidaSaldoMatchPoint` (caixa.prg:11322-11375) é a função que valida se o vendedor tem saldo
suficiente de pontos: `saldo = (ganho+clube+sony+natal+pontos) - (usado+usado_natal+usado_vr+
baixa_manual)`; se insuficiente, alerta **"O saldo de "+nome+" e : "+saldo+"^ Resgate Match Point
nao permitido !"** (caixa.prg:11365).

### 4.3 `LancaFinanceira` — plano de financiamento vinculado a produto

Além do padrão geral, exige um **Plano** (`ftabplan`) compatível com a condição de pagamento do
pedido — cada plano só pode ser usado com uma condição específica (CS/C2/C3/C4), com exceções por
usuário master ou por uma lista hardcoded de nomes de usuários (`"JORGE IVETE LIANE ANGELAM AMARA
ROBERTOC"`, caixa.prg:11786) — o comentário associado (`SR9226138 - Retirada de Hardcode de
usuarios desligados dos fontes do GAN`) indica que esse hardcode deveria ter sido removido mas não
foi completamente. Regra de produto elegível: plano 5005 exige que todos os itens do pedido sejam
produtos Philips de uma whitelist fixa (`PI21PT836A_PI21PT838A_PI29PD860A_PI29PT656A_PI29PT658A`),
senão bloqueia com **"Nao posso aceitar, existem codigos nao aceitos neste plano."**
(caixa.prg:11800-11832).

🔴 **Achado de possível bug de migração:** para os planos `"5310 5324 4320 4324 1109 1124"`, o
caminho **Oracle** seta `lFalha=.T.` (bloqueia) quando a combinação valor+plano+produto bate na
whitelist, enquanto o caminho **legado DBF** seta `lFalha=.F.` (libera) para a mesma condição
(caixa.prg:11849 vs. 11858) — lógica efetivamente invertida entre os dois caminhos. Precisa ser
confirmado com o time antes de decidir qual comportamento é o correto para a reescrita.

### 4.4 `CredSimpl` — Crediário Simplificado (tela completa)

Tela de lançamento/edição de contratos CS/C2/C3/C4 (caixa.prg:1314-1631). Pontos centrais:
- Contrato deve começar com "F" seguido de número (`left(cx1,1)=="F" .and. val(right(cx1,7))>0`).
- Bloqueia usar "CONSUM" como nome de terceiro comprador se o cliente titular não for também um
  consumidor genérico (proteção contra fraude/erro de cadastro) — caixa.prg:1412 **[INFERÊNCIA]**.
- Cada plano de financiamento só é aceito com uma condição de pagamento específica (mesma lógica
  de `LancaFinanceira`), com o mesmo hardcode de usuários privilegiados.
- Texto fixo informativo: **"ATENCAO: Cond.80 c/10dd. Cond.69 c/5dd. Cond.68 c/2dd. Cond.51
  c/0dd."** (caixa.prg:1414) — prazos de carência por condição.
- Regra específica plano 5005 (só produtos Philips da mesma whitelist da seção 4.3) e plano 8310
  (válido só se a data de emissão do contrato for ≤ 30/04/2002 — **[INFERÊNCIA] código morto/
  vestigial**, sem efeito prático hoje).
- 🟡 **Inconsistência de `ttip`:** a listagem de contratos existentes filtra `ttip==5`
  (caixa.prg:1329,1341), mas a gravação de novo lançamento usa `ttip==7` (caixa.prg:1555) —
  contratos recém-lançados não reaparecem na mesma tela de edição em execuções futuras. Pode ser
  proposital (5=pendente de outro módulo, 7=confirmado no caixa) mas precisa esclarecimento.

### 4.5 `LancaBonus` — bônus/subsídio/buyback (dois sub-fluxos por data)

Ticket de origem: `WDB RFS14123`. Existem dois sub-fluxos coexistindo, selecionados por data:
- **A partir de 24/11/2010** (caixa.prg:13361-13487): separa bônus em dois registros simultâneos
  — "subsídio" comum (banco 65) e "buyback" (banco parametrizado via régua `_BUYBACK_BANCO`),
  este último integrado a um sistema de vouchers (`VoucherBuyBack("D"/"C",...)`). É a **única**
  função do grupo que pode gravar dois registros do mesmo `ttip` na mesma transação.
- **Antes de 24/11/2010** (Else, caixa.prg:13488-13736, mantido por retrocompatibilidade): cálculo
  manual de bônus por produto via tabela `frsbonus` (faixa mínima/máxima por produto/filial/data),
  com pergunta obrigatória **"E' compensacao de tributos?"** que decide o banco de destino (76 ou
  65). Mensagem quando não há bônus aplicável: **"Nao temos BONUS nestes pedidos, fale com
  Suprimentos...2"** (caixa.prg:13715) — o sufixo `"...2"` sugere uma mensagem irmã `"...1"` em
  outro ponto do sistema, não localizada nesta apuração.

### 4.6 `VerificaPromVisa` / `ValidaPromVisa` — promoção de instalação por bandeira

Ticket `SSE 541327`. Se o valor pago em bandeiras elegíveis (lista via régua
`_TBCOPROMOCAOVISA`) não atinge o mínimo (`_VLRMINPROMOCAOVISA`), a função **desfaz
automaticamente** os lançamentos de "instalação promocional" já inseridos (remove o marcador
técnico de Quebra de Caixa de R$0,01 com `tdoc="QB"`, seu espelho em `TLOJ_L`, e os registros de
serviço pendente em `FRSERV_TMP`) e alerta: **"Houve exclusao de instalacao promocional ^ motivo:
nao enquadramento na promocao de instalacoes visa. ^ Rec. minimo : R$ "+valor+" em bandeira VISA ^
Avise o vendedor"** (caixa.prg:12602-12604). `ValidaPromVisa` confere se ainda há cota diária
disponível (`ConsultaId("PROMVISA") < Regua("_LIMPROMOVISA")`).
🟢 Achado técnico útil: o registro de Quebra de Caixa de **exatos R$0,01** é usado como marcador
técnico de "promoção ativa" em outros pontos do sistema, não representa uma quebra de caixa real.

### 4.7 `ConfRecCX` — conferência de recebimento no fechamento (função central de casamento de valores)

`ConfRecCX(pLancs, pRecs, pTipo, ...)` (caixa.prg:12652-13235) valida se os valores lançados no
caixa (`pRecs`, um array indexado por tipo de transação) batem exatamente com o esperado pelas
condições de pagamento dos pedidos/notas vinculados (`pLancs`), incluindo suporte a condição
múltipla (`ccpgto=="ZZ"`, rateio entre até 4 formas via `fcpgmult`).
- **Cobrança Escritural é exclusiva**: se houver valor em `pRecs[16]` e em qualquer outra posição
  simultaneamente, bloqueia: **"Nao sera permitido lancar condicao de pagamento de^Cobranca
  Escritural com outros tipos de pagamento!"** (caixa.prg:12678-12679).
- **Quebra de Caixa como coringa de arredondamento**: após abater todos os valores esperados, a
  posição 10 (Quebra de Caixa) é usada para absorver qualquer sobra remanescente antes de decidir
  se a conferência falhou — funciona como margem de tolerância do fechamento (caixa.prg:13065-13079).
- Mensagens finais de divergência: **"Voce nao recebeu os pedidos de acordo^com as condicoes
  informadas pelo vendedor"** (pedido) / **"...as notas fiscais..."** (NF) (caixa.prg:13083-13085).
- 🔴 **Achado — mensagem de erro desativada silenciosamente**: a validação de Troco em Lista de
  Casamento (`LC_ValidaLanc`, todos os pedidos/NFs devem pertencer à mesma lista) continua
  bloqueando (`lRetVal:=.F.`) quando inconsistente, mas a mensagem explicativa que informaria o
  motivo ao usuário está **comentada/desativada** em ambos os caminhos Oracle e legado
  (caixa.prg:13102,13118) — o operador só vê a rejeição, sem entender por quê. Decidir
  explicitamente na reescrita se essa mensagem deve ser reativada.
- Verificação de devolução em uso por outro processo, implementada de forma redundante em três
  variantes de código (SQL direto, Oracle via `TLOJTRCX`, DBF legado) com a mesma mensagem:
  **"A Devolucao "+chave+"^ja encontra-se utilizada por outro processo!"** (caixa.prg:13156,
  13184, 13216) — candidata a unificação na reescrita.

### 4.8 `ValidaVinc` — vínculo obrigatório entre serviços (venda casada)

`ValidaVinc(aDados)` (caixa.prg:13236-13341) garante que serviços cadastrados como "vendidos em
conjunto" (`FTABVINCSRV`) apareçam nas mesmas quantidades no pedido — se faltar algum código
vinculado ou as quantidades não baterem, bloqueia: **"Ha criterios nao atendidos para a Acao
Promocional de^Venda Simultanea de Servicos.^Por favor, consulte o vendedor."** (caixa.prg:13320).

### 4.9 Funções auxiliares menores

- `verif_TP` (caixa.prg:459-570) — decide se um pedido com condição "TP" tem uma troca (`FTROCAS_ORM`)
  não cancelada vinculada; sem essa vinculação e sem `FCARPED->cbonus_apr` preenchido, o TP não é
  liberado. Comportamento permissivo por padrão se o pedido não for encontrado.
- `trade_in92` (caixa.prg:778-826) — para pedidos da tabela "92" (campanha Trade-In), força a
  impressão de "termos de doação" (`FTDOACAO`) vinculados antes do fechamento: **"Atencao !
  Imprimir termos de doacao para campanha Trade IN !"** (caixa.prg:822) — regra documental/jurídica
  amarrada ao fechamento de caixa.
- `nr_procard` (caixa.prg:1635-1659) — número do cartão (Cetelem/Aura) obrigatório em promoções:
  **"O numero do cartao deve ser informado !!"** (caixa.prg:1653).
- `lsttroca` (caixa.prg:1662-1707) — ao faturar NF vinculada a Lista de Casamento, gera um novo
  identificador de "AF" e atualiza em lote os registros de `LSTCASAM` associados.
- `valida_ant` (caixa.prg:1749-1759) — em dia de feriado, impede reprocessar o mesmo pedido do
  mesmo cliente já faturado (`TLOJFAT`) naquele dia — sem mensagem de erro própria associada.
- `vr_crsimpl` (caixa.prg:1094-1308) — valida proporção entre Crediário Simplificado e cartão
  "Fast Aura": Fast Aura é obrigatório para C2/C3/C4 (**"Devera ser passado algum valor no CARTAO
  FAST AURA !"**, caixa.prg:1251); limites de piso/teto por condição (R$2.700 a R$30.000, com uma
  possível inconsistência entre o texto da mensagem "2.700,00" e o teste real `<0` em vez de
  `<2700`, caixa.prg:1256 **[INFERÊNCIA] possível bug**); proporção máxima de 36x o valor no Fast
  Aura (exceção para C2 "conforme orientação do Shimada", caixa.prg:1281) ou 20x para C4.
- `Disp_PagtoVinc` (caixa.prg:11380-11483) — consulta somente-leitura de documentos de pagamento
  vinculados a uma NF; comentário do próprio autor aponta débito técnico: `// TODO (TLOJMOV) -
  tratar softseek` (caixa.prg:11408).
- `ValidaEndEnt` (caixa.prg:11488-11581) — valida/sincroniza endereço de entrega do cliente contra
  a base DNE antes da venda (projeto NFC-e); corrige automaticamente divergências de logradouro
  quando a base DNE tem o dado oficial, bloqueia com mensagens específicas quando o CEP não existe
  na base. Pedidos tabela "LC" (leasing/consórcio, **[INFERÊNCIA]**) não passam por essa validação.
- `BxaDevolCtaReceber` (caixa.prg:13769-13960) — baixa automática de título de contas a receber
  (`TCREC`) vinculado a devolução no momento do lançamento no caixa; só baixa títulos previamente
  travados por um usuário fictício "BLOQ.CAIXA" ou sem usuário de baixa.
- `VerificaTcrec` (caixa.prg:14100-14128) — libera títulos `TCREC` "órfãos" (sem lançamento
  correspondente em `TLOJMOV` há mais de 7 dias) que poderiam bloquear indevidamente novo
  lançamento de caixa; controlado pela régua `_CAIXA_VERIFICATCREC`.
- `ValidarCodCliente` (caixa.prg:14080-14098) — 🟡 **possível bug de copy-paste**: o parâmetro
  `ChavePed` recebido pela função nunca é usado no corpo; a busca do pedido usa a variável pública
  global `x` em vez do parâmetro — só funciona corretamente se `x` já estiver com o valor correto
  no momento da chamada.

## 5. Faturamento Antecipado e Venda Futura (`FatAntec`, `caixa.prg`)

`FatAntec` (caixa.prg:10109-11031) é a rotina de emissão de remessa/NF para pedidos de venda
futura/antecipada — um fluxo extenso com ~30 validações em cascata (cada uma interrompe com
`Loop` se falhar), sobre as tabelas `TLOJFAT` (pedido antecipado) e `TLOJVF`/`TLOJVFCP` (venda
futura). `buscapedant` (caixa.prg:11032-11296) é a tela de busca do pedido antecipado usada por
`FatAntec` em modo visualização.

### 5.1 Máquina de estados de venda futura/remessa

Os campos `TLOJFAT.fflag` e `TLOJVF.vflag` controlam o estado do processo:
- **`≠ 3`**: pedido/NF pendente, ainda pode ser processado.
- **`2`** (só em `vflag`): parcialmente remetido/em andamento.
- **`3`**: totalmente atendido/expedido — bloqueia reprocessamento (**"Pedido ja' Atendido..."**,
  caixa.prg:10241; **"Ja' foi atendida a Venda Futura NF:"+num**, caixa.prg:10506).
- **`9`** (só em `fflag`): emissão de remessa foi **interrompida** — exige inutilização manual da
  NF pela TI, sem caminho automático de recuperação: **"...teve Emissao NF de Remessa^interrompida.
  Solicite ao Suporte de TI a inutilizacao da NF."** (caixa.prg:10244-10245).

Recomenda-se modelar isso como enum explícito na reescrita (`PENDENTE`, `PARCIAL`, `ATENDIDA`,
`EMISSAO_INTERROMPIDA`) em vez de flags numéricas soltas.

### 5.2 Bloqueios em cascata antes de emitir (seleção)

- Filial 6V nunca permite Faturamento Antecipado (caixa.prg:10186, "CDEXTREMA-Panegassi-17/05/2020").
- Restrito a tabelas de CD/Depósito (`cTbl<"79"` + lista específica); comentário do autor revela
  exceção adicionada informalmente a pedido de um gestor nomeado, sem lógica documentada
  (caixa.prg:10247, "26.07.07 tab. 59 na regua a pedido Sr. Mario ... n�o tem logica psdjenir").
- Pedido de TROCA não pode ser remessado por este módulo (**"Nao pode ser feita a remessa de
  pedido gerado pelo sistema TROCAS !"**, caixa.prg:10274).
- Leasing/financiamento sem confirmação de pagamento bloqueia a remessa (caixa.prg:10277).
- IMEI/Hexa pendente de captura bloqueia (**"Este pedido nao esta com os HEXAs/IMEIs devidamente
  capturados."**, caixa.prg:10285) — mas ver 5.3 para uma exceção que virou regra permanente.
- Nota de Venda Futura já devolvida bloqueia nova remessa (caixa.prg:10333).
- Itens inconsistentes por devolução parcial de VF são **removidos automaticamente** do pedido
  antes de prosseguir, com aviso: **"Este pedido possuia itens inconsistentes, os quais foram
  apagados.^Revise o pedido !"** (caixa.prg:10411).
- Bloqueio de faturamento interestadual (ticket "RFS 22641", caixa.prg:10876) e de cutoff de
  entrega expirado (ticket "RFS 36380 - Cardápio de Entrega", caixa.prg:10884).

### 5.3 Regra de pack (embalagem) e atendimento parcial

Fora da filial "Fast Life", o pedido **precisa estar 100% "packeado"** para emitir remessa
vinculada (**"Para emissao de remessa vinculada o pedido ^ deve estar totalmente packeado."**,
caixa.prg:10695) — não há atendimento parcial. Na filial Fast Life, atendimento parcial é
permitido com aviso (não bloqueio), exceto quando há item de bonificação envolvido, que sempre
bloqueia atendimento parcial (**"Nao e permitido ATENDIMENTO PARCIAL quando pedido possui
bonificacao..."**, caixa.prg:13701 [nota: citação de `FatAntec`, linha efetiva ~10701]).
Um bloco de código morto (caixa.prg:10648-10681) preserva a regra anterior à revisão "CH0138562
Estoque Negativo - saquino - Fev/2017", como rastro histórico da mudança.

### 5.4 IMEI pendente: de bloqueio a permissão condicional (mudança de comportamento)

A checagem `PedidoTemHexaPendente` **antes era pulada para pedidos de retirada** (código
comentado, caixa.prg:10925-10927/10988, "Bruno Pereira - 11/09/2017 - Projeto CheckOut Fase 3") —
hoje se aplica sempre. Na decisão final de emissão, se há hexa pendente e não é retirada, o
sistema **não bloqueia mais a remessa**: apenas marca a nota como pendente e avisa (não
bloqueante): **"A Remessa sera gerada apos a captura do IMEI pelo deposito!"** (caixa.prg:10990).

### 5.5 Decisão final de emissão

Dentro de `rec_lock(FCARPED)`: `cAcao="V"` (Cupom + Nota) se `Fil_ImprimeVV()` for verdadeiro,
senão `cAcao="R"` (Nota Fiscal de Remessa). Override REQ02.02 ("Marcelo Correia", caixa.prg:10978-
10986): em filial CD (não loja-CD) e cliente Pessoa Física ou Pessoa Jurídica não-contribuinte,
força `cAcao="R"`. O "processo antigo" (sem venda futura) está **definitivamente desativado**:
**"Processo antigo bloqueado."** (caixa.prg:10997-10999) — código morto mantido por rastreabilidade.

### 5.6 `buscapedant` — regra especial para Lista de Casamento

Ao buscar pedido antecipado para tabela "LC", só considera elegível (`lPedOk`) o pedido cujo
cliente seja um dos noivos cadastrados em `LSTCOBS` (`bnoiva`/`bnoivo`) — não qualquer convidado.
Um bloco grande de busca via índice DBF legado foi substituído por consulta SQL parametrizada sob
o comentário recorrente `WDB GOLDENFRIDAY` (caixa.prg:11034, 11086-11099), sugerindo um projeto
interno (possivelmente relacionado a Black Friday) que motivou a reescrita — não documentado
explicitamente no código além do nome.

### 5.7 Outras funções pequenas do arquivo (fim de `caixa.prg`)

- `BloqLancCaixaSemId` (caixa.prg:14032-14057) — bloqueia lançamento no caixa por falta de
  identificação em entregas normais (exceto retirada/correio/troca/multirremessa/convidado LC).
- `ValidaBolAutomatico` (caixa.prg:14060-14073, ticket `IN88588573` SEV1) — detecta boleto
  automático já pendente para o mesmo pedido, para evitar lançamento duplicado.
- `PedGanValNum` (caixa.prg:14152-14168) — valida formato do número de pedido dentro da chave GAN;
  mensagem com erro de digitação original preservado: **"Numero do pedigo GAN invalido"**
  (caixa.prg:14161).
- `cxAviso` (caixa.prg:11298-11321) — exibe aviso obrigatório do dia (tabela `MENSCAIXA`) e
  **trava o fluxo em loop** até o operador confirmar explicitamente a leitura.
- `ValidaHorarioCorteTransp` (caixa.prg:13745-13768, projeto NFC-e) — bloqueia confirmação de
  pedido com entrega amanhã se o horário de corte da transportadora já passou: **"HORARIO DE CORTE
  ULTRAPASSADO: "+hora+" ALTERE A DATA DE ENTREGA"** (caixa.prg:13760).
- `ValidaDataCaixa` (caixa.prg:13964-13975) — impede lançamento em caixa já fechado (possivelmente
  em outro terminal): **"Este caixa nao esta aberto p/ o dia..."** (caixa.prg:13969-13971).

### Observação geral sobre débito técnico (seções 4 e 5)

Praticamente toda função de volume nestas duas seções mantém **dois caminhos de código quase
idênticos** — um via SQL/Oracle, outro via navegação DBF nativa — herança da migração incremental
`RFS36907` (múltiplas sub-fases, vários autores ao longo de 2019-2021). Isso não é regra de
negócio adicional (a regra é a mesma nos dois ramos, exceto onde citado como divergência real em
4.3); é dívida técnica de migração a não replicar na reescrita Java — a nova implementação deve
ter **um único** caminho de acesso a dados.

## 6. Lacunas conhecidas / pendências para validação humana antes de codificar

As seções abaixo **não foram confirmadas por leitura de corpo de função** nesta rodada de apuração
(os agentes de pesquisa dedicados a esses arquivos ainda não retornaram texto final consolidado no
momento em que este documento foi fechado). **Não interpretar a ausência de conteúdo como "a regra
não existe"** — apenas como investigação pendente. Recomenda-se uma rodada de apuração dedicada a
cada item antes de qualquer reimplementação em Java desses trechos específicos:

1. **Motor de autorização TEF em tempo real** (`procTefSite`, `RecTefSite_Apura`,
   `IsPedidoVTEXcomBoletoOuComGiftCard`, `ValidaNSU`/`ReagrupaNSU` em profundidade, e especialmente
   `ChamaSitef` — `caixa_lib.prg:6835-10142`, `24291-24846`, `44232-44344`): como uma transação é de
   fato autorizada em tempo real junto à operadora/adquirente, e **o que acontece exatamente quando a
   comunicação com a operadora falha** (timeout, indisponibilidade do SITEF). Esta é a lacuna mais
   crítica do documento — o pedido original do levantamento destacava esse ponto explicitamente.
2. **Emissão de cupom fiscal ECF/NFC-e com dados de TEF** (`caixa_at.prg`, `caixa_ecf.prg`,
   `nfp_ecf.prg`): como COO/CRO/CCF e dados de autorização/NSU são impressos no cupom, e o que
   acontece se a emissão falhar após o TEF já ter sido autorizado.
3. **Cancelamento de TEF** (`acc_cancelatef.prg`): condição exata de prazo/status/perfil para
   permitir cancelamento, o que é revertido no banco, e a regra especial ligada à constante
   `_nVrCampBradesco` (já confirmada em uso dentro de `LancaPOS`, seção 1.1, como "valor mínimo de
   campanha Bradesco" — mas a lógica completa de cancelamento em si não foi lida).
4. **Bloqueio de fechamento de caixa — rotina de desbloqueio** (`desbloqfechamcaixa.prg`): a régua
   `_BLOQCAIXADT_RETRO` e a flag `TLOJSDO->ldesb_fech` já foram confirmadas em uso (seção 2.6), mas
   quem seta `ldesb_fech`, quem tem permissão para desbloquear e como isso é auditado ainda não foi
   lido diretamente em `desbloqfechamcaixa.prg`.
5. **TEF via site — manutenção manual** (`mantefsite.prg`): tela de correção manual de registros
   `TEFSITE`, ainda não lida.
6. **Estrutura/telas de `TLOJTEF`** (`cdc_tlojtef.prg`, `cria_tlojtef.prg`, `ver_tlojtef.prg`) e
   **pendência de caixa** (`ss_gan_cor_pendcx.prg`, `ss_gan_menu_pendcx.prg`) — ainda não lidos.
7. **Funções de TEF/caixa em `ganlib1.prg`-`ganlib3.prg`**: `Checa_fat_loja`, `PegaBandeiraCartao`,
   `NumParcTEF` (parcelamento mínimo/máximo permitido para TEF), `LogGravaGY` (log de auditoria
   ligado a NSU/garantia estendida) — ainda não lidos.
8. **`SalvaRegTLOJTEF` (`ganlib5.prg:19249`)**: identificada como a função central de **persistência**
   do registro de transação TEF (grave-se um TEF, valide-se antes de gravar) — ainda não lida em
   detalhe. Dado seu papel central, é uma prioridade alta para uma próxima rodada.
9. **`RetBandeiraCartao` (`ganlib5.prg:38700`)**: determinação de bandeira do cartão e sua relação
   com a integração SITEF/GETNET — ainda não lida em detalhe.
10. **Emissão/consulta de ECF (Redução Z, validação de cupons)** em `ganlib4.prg`
    (`NFP_LerECF`, `NFP_LerRedZECF`, `sfValidCupons`, etc.) — já mapeadas por um agente mas ainda sem
    síntese de regras de negócio entregue.
11. ~~Demais funções de pagamento/crédito em `caixa.prg`~~ — **RESOLVIDO** após o fechamento
    inicial deste documento: `LancaBoleto`, `LancaFinanceira`, `LancaQuebraCaixa`,
    `LancaConsorcioBB`, `LancaCartaoBNDES`, `LancaGMP2`, `LancaTP`, `LancaMatchPoint`, `LancaBMG`,
    `LancaLeasing`, `CredSimpl`, `LancaTrocoLC`, `LancaConcessaoCredito`, `LancaBonus`,
    `VerificaPromVisa`/`ValidaPromVisa`, `ConfRecCX`, `ValidaVinc` e `FatAntec`/`buscapedant`
    (faturamento antecipado/venda futura) foram lidas em profundidade e documentadas nas seções
    **4** e **5** acima. Não foram lidas as ~300 funções restantes do arquivo fora desse escopo
    (telas/relatórios sem relação direta com pagamento/TEF/venda futura) — não são consideradas
    lacuna, apenas fora do escopo deste levantamento.

### Achado já confirmado que resolve parcialmente o item 11 acima

`caixa.prg` é a **tela/UI do caixa** (menu principal, sem opção "Fechar Caixa" — ver seção 2.9), que
delega grande parte da lógica de negócio para `caixa_lib.prg` (seções 1-3 deste documento) e para
módulos externos ao diretório `gan2` atualmente disponível (`Menu_Processos`, `OperacaoDiretasTEF`).
`caixa.prg` e `caixa_old.prg` são quase idênticos (25 linhas de diferença), com um rollback parcial
de uma validação do chamado `PRB0012515` (cliente sem vínculo de serviço) nas linhas ~286-333 — o
comportamento exato dessa diferença ainda precisa ser detalhado.

### Nota sobre o processo de apuração

Um dos 9 agentes de pesquisa originalmente designados para o motor de autorização TEF (item 1 acima)
teve uma primeira execução inválida (retornou apenas um status de espera por sub-agentes próprios em
vez de ler o código diretamente) e foi reiniciado com instrução explícita para ler o código
diretamente; o resultado dessa segunda tentativa ainda não havia retornado no momento do fechamento
deste documento.
