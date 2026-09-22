# Domínio: Financeiro — Boletos Bancários (Emissão, Registro e Baixa)

> Reconstrução de regras de negócio a partir da leitura integral de `retbolbrad.prg`, `manbolbrad.prg`,
> `bolbrad_pedido.prg` e `baixa_bolcomreg.prg`, e da leitura completa das rotinas de boleto localizadas por
> grep em `ganlib1-6.prg` (`procRetBoleto`, `BscPedBoleto`, `RetBolMailFin`, `GeraBolRegistrado`,
> `EnvBoletoRegistrado`, `GeraBolRegistro`, `LifeTimePedido`, `GravaLogPedBol`, `AtualizaTabelaBolReg`,
> `InsereRegistroBolReg`, `RetBolBanco`, `AdicionaFPOcorr`, `PedidoBolReg`, `IdNumBoleto`, `RetValorBoleto`).
> Base de dados: `docs-claude/data-model/08-financeiro-boletos-pagar-ocorrencias.md` (tabela `RETBOLBRAD`).
> Escopo Fase 2, módulo Financeiro/Boletos — cobre exclusivamente emissão, registro e baixa de boletos
> bancários (Bradesco e Santander). Não cobre Nota de Débito (`JNDEB`), liberação de entrada (`ENTLIB`) nem
> boletim de avaliação de vendedor (documentados em `08-financeiro-boletos-pagar-ocorrencias.md`).

## Descoberta central: dois modelos de boleto coexistem no GAN

O código revela dois fluxos de boleto bancário **totalmente distintos**, com tabelas, integrações e rotinas de
baixa próprias. Confundi-los é o erro mais provável ao reimplementar este domínio:

1. **"Boleto SEM registro"** — o boleto é apenas informado ao cliente (nº do "nosso número" = chave do pedido)
   sem que o GAN registre previamente o título junto ao banco. A confirmação de pagamento chega por **arquivo de
   retorno bancário** (Bradesco `.ret` / Santander `.txt`) processado por `retbolbrad.prg` → `procRetBoleto()`
   (`ganlib2.prg:48734`). É o fluxo coberto pela tabela `RETBOLBRAD`. Usado em loja (código de banco 45) e no
   site/e-commerce (código de banco 8 = Bradesco Internet; código 15 = Santander).
   Fonte: `ganlib2.prg:34217-34237` (textos de comprovante de caixa "BOLETO SEM REGISTRO" para os bancos 8 e 45).

2. **"Boleto COM registro" / "Cobrança Escritural"** — o GAN registra o título junto ao banco **antes** da
   emissão, via mensageria (IBM MQ) para um barramento ESB (`QL.SENDERBANKBILLET.GAN.ESB.SYNC.IN` /
   `QL.SENDERBANKBILLET.ESB.GAN.SYNC.IN`), recebendo de volta URL de acesso e linha digitável do boleto já
   registrado. A baixa desse título não vem de um arquivo de retorno bancário lido diretamente pelo GAN, mas de
   um **arquivo gerado pelo SAP** (interface SAP × GAN, PPM 1014 / ZFI078), processado por
   `baixa_bolcomreg.prg`. Rastreado pelo projeto interno **RFS 28702 — "Boleto Bradesco Registrado"** (comentários
   espalhados por `ganlib1.prg`, `ganlib2.prg`, `ganlib3.prg`, `ganlib4.prg`). Tabela própria: `BOL_REGISTRO`
   (não documentada no data-model consolidado — **achado novo**, ver seção própria abaixo).
   [INFERÊNCIA] — não localizada DDL de `BOL_REGISTRO`; estrutura reconstruída apenas pelos `INSERT`/`UPDATE`
   vistos em `InsereRegistroBolReg`/`AtualizaTabelaBolReg` (`ganlib4.prg:69731`, `ganlib4.prg:69989`).

Essa distinção explica por que existem **dois arquivos de baixa separados**: `retbolbrad.prg` (baixa de boleto
sem registro, via retorno bancário direto) e `baixa_bolcomreg.prg` (baixa de cobrança escritural/boleto com
registro, via arquivo do SAP). Fonte: comentário explícito em `ganlib1.prg:3653-3654`: *"Por Enquanto nao podera
receber no caixa Contribuição Escritural (Boleto com Registro) junto com outras condições, sendo assim será
bloqueado."*, e alerta em `ganlib1.prg:3679-3682`: *"Nao sera permitido Informar condicao de pagamento de^Cobranca
Escritural com outros tipos de pagamento!"*.

[INFERÊNCIA — validação humana recomendada] Essa restrição de não-mistura está condicionada a
`myat(pcTab,"F7_FL_")>0` (`ganlib1.prg:3655`), isto é, aparentemente restrita às tabelas de venda **"F7"/"FL"**
("Fast Life", grifo encontrado em vários outros pontos do código como `myat(...,"F7_FL_")>0 // Fast Life` —
`ganlib2.prg:1894`, `ganlib2.prg:2062`). Não ficou confirmado se a Cobrança Escritural (boleto com registro) é
usada **apenas** no canal Fast Life ou se essa é só a tabela onde a restrição de mistura de pagamento foi
implementada — recomenda-se confirmar com o time de negócio se o boleto registrado (RFS 28702) circula também em
tabelas fora do Fast Life.

---

## 1. Emissão do boleto SEM registro

O boleto "sem registro" não tem uma rotina de "geração" propriamente dita que chame um banco: ele é
simplesmente **a condição de pagamento "BO"** escolhida no pedido (`fcarped->ccpgto == "BO"` ou faixa em
`FCPGMULT` com pagamento múltiplo). O "nosso número" apresentado ao cliente é derivado diretamente da chave do
pedido (`empresa + filial + pedido + tabela`), não de um número sequencial pedido ao banco.

O controle de vida do boleto é feito pela tabela **`FPEDBOLGER`** (todos os pedidos que geraram boleto), gravada
pela função `GravaLogPedBol()` (`ganlib2.prg:75743`), chamada no momento em que o pedido é fechado com condição
de pagamento boleto. Essa função:
- Localiza um registro existente em `FPEDBOLGER` pela chave `cEmp+cFil+cPed+cTab+cTipo` (`cTipo` = `"P"` pedido
  normal ou `"S"` serviço faturado em NF) e valor batendo (`cvalor_bo`), ou cria um novo (`fpedbolger->(DbAppend())`).
- Se `plGeraBolReg` (parâmetro que indica boleto **registrado**) for `.T.`, delega a emissão a
  `EnvBoletoRegistrado()` — ver seção 2. Caso contrário (boleto sem registro — o caso normal do fluxo
  `RETBOLBRAD`), apenas grava/atualiza `fpedbolger->cnum_bo` e `fpedbolger->cvalor_bo`, obtendo um número via
  `PegaID("BOLETO")` (sequência genérica do sistema) ou, se o pedido vier do site/VTEX, via
  `PegaNumeroBoletoVTEX(cPedidoVTEX)`.
  Fonte: `ganlib2.prg:75743-75862`.

## 2. Emissão do boleto COM registro (RFS 28702 — "Boleto Bradesco/Santander Registrado")

Quando o parâmetro de sistema `BOL_REGISTRADO` está habilitado (tabela `PARAMGAN`, verificado por
`ParamHabilitado("BOL_REGISTRADO")` — `ganlib4.prg:69106`) — e, se a régua `_BOL_ON_ALL_FIL` contiver `"NAO"`,
também exige que a filial conste da régua `_BOL_ON_FILIAL` — a função `GeraBolRegistrado(cNumFilial)`
(`ganlib4.prg:69140`) retorna `.T.` e o fluxo de **registro prévio** é acionado.

### 2.1 Fluxo de emissão

1. `EnvBoletoRegistrado(nEmpresa, cFilPed, nNumPed, cTabPed, nVlTotBoleto, nVlServico, nRetNumBol, @cMsgErro, ...)`
   (`ganlib4.prg:69167`) monta os dados cadastrais necessários:
   - Se `lViaPedido` (boleto do pedido de venda `FCARPED`): busca cliente (`SCADGER`), endereço de entrega
     (`SCADGERE`) e cidade (`SCADCID`). Erros literais: **"Codigo do Cliente ... nao localizado na base
     SCADGER."**, **"Sequencia ... nao encontrada no End. do Cliente."**, **"Cod. Cidade ... nao localizado na
     base SCADCID."** (`ganlib4.prg:69249,69263,69273`).
   - Se não (boleto de serviço lançado direto na Nota Fiscal, `cTipoVenda := "N"`): busca os mesmos dados a
     partir de `FRSERV_TMP`/`SCADGER`, com mensagens equivalentes (`ganlib4.prg:69318,69335`).
   - O "nosso número" interno (`cNossoNumero`) é `filial + pedido + tabela` (sem dígito verificador).
2. `EnvBoletoRegistrado` delega a `GeraBolRegistro(...)` (`Static Function`, `ganlib4.prg:70119`), que:
   - **Apaga** qualquer registro anterior em `BOL_REGISTRO` para a mesma chave
     `empresa+filial+pedido+tabela+tipo_venda` (`DELETE FROM bol_registro ...`) — ou seja, cada tentativa de
     emissão zera o registro anterior daquele pedido antes de tentar de novo.
   - Monta a data de emissão (hoje) e a data de vencimento: **D+1** por padrão, ou um prazo maior
     (`FDataBoleto(cTabela)`) quando a tabela de venda está nas réguas `_BOL_VENC_CORP` ou `_TABCORP2` **e** o
     cliente é pessoa jurídica (`scadger->rpessoa=="J"`) — regra herdada do boleto sem registro
     (comentário explícito: *"Equalizada a regra de vencimento utilizado no Boleto Sem Registro
     (libintegrator.prg)"*, `ganlib4.prg:70184`).
   - **Bifurca por data de corte** (`date() > ctod(left(regua("_BOLETOSANTANDER"),8))`, `ganlib4.prg:70193`):
     - **Depois** da data de corte configurada na régua `_BOLETOSANTANDER`: monta um payload JSON no formato
       `senderRegisterBilletRequest` (padrão mais novo, cobre tanto Bradesco quanto Santander via o mesmo
       contrato ESB) e publica na fila `QL.SENDERBANKBILLET.GAN.ESB.SYNC.IN`.
     - **Antes** da data de corte: monta um payload JSON no formato legado, específico Bradesco
       (`merchant_id`, `pedido`, `comprador`, `boleto`, `registro`), na mesma fila.
   - Em ambos os casos, grava a tentativa em `BOL_REGISTRO` (`InsereRegistroBolReg`, com o JSON de request na
     coluna de auditoria) **antes** de enviar, e aguarda síncronamente a resposta na fila
     `QL.SENDERBANKBILLET.ESB.GAN.SYNC.IN` (timeout de 60s no formato novo / 180s no legado —
     `ganlib4.prg:70271,70400`).
   - Ao responder, grava a URL de acesso, a linha digitável formatada e o código/mensagem de status em
     `BOL_REGISTRO` via `AtualizaTabelaBolReg()` (`UPDATE bol_registro SET url_banco=..., linha_dig=...,
     cod_retorno=..., msg_retorno=... WHERE num_boleto=?`).
   - Se o MQ não responder ou a URL retornar vazia, a operação falha com a mensagem literal: **"Nao foi possivel
     a geracao do BOLETO junto ao Operador.^Solicite ao vendedor escolher uma outra forma de pagamento.^Codigo:
     ... Mensagem: ... Detalhes: ..."** (formato novo) ou **"...junto ao Bradesco..."** (formato legado).
     Fonte: `ganlib4.prg:70316-70321,70447-70452`.
3. `GravaLogPedBol` tenta a emissão até `Val(regua("_BOL_NUM_ENVIOS"))` vezes (`nTentativas`). Se todas
   falharem, grava uma ocorrência (`FP_OCORR`, código `"S1"`) com o texto **"FALHA NA GERACAO BOLETO JUNTO AO
   OPERADOR"** e mostra ao operador o alerta com o motivo (`ganlib2.prg:75782-75801`). Se tiver sucesso, grava
   ocorrência **"BOLETO GERADO JUNTO AO " + RetBolBanco(...)** (nome do banco — "BRADESCO" ou "SANTANDER",
   deduzido a partir da URL retornada, `ganlib5.prg:26707-26744`).
4. Ao concluir com sucesso, o sistema **não imprime mais o boleto na tela**: a mensagem final instrui o operador
   a **"acessar a tela de consulta do pedido e pressionar ENTER na condicao de pagamento"** para reenviar o link
   por e-mail ou copiá-lo (`ganlib2.prg:75857`, e ver `BolEnviaEmail`, `ganlib4.prg:69761`, que envia por e-mail
   o link + linha digitável ao(s) e-mail(s) cadastrados do cliente).

### 2.2 Consulta de um boleto registrado

`PedidoBolReg(cCondPgto, nEmpresa, cFilPed, nNumPed, cTabPed, @cUrlBoleto, @cLinhaDig, @cNumBoleto, cTipoVenda)`
(`ganlib4.prg:69558`) só atua se a condição de pagamento do pedido for `"BO"`; busca em `BOL_REGISTRO` por
`empresa+filial+pedido+tabela` (e, em caso de mais de um resultado — reemissão —, também por `tipo_venda`).

### 2.3 Achado técnico: `AtualizaTabelaBolReg` documenta responsabilidade dividida com o ESB

Comentário relevante em `ganlib4.prg:69735-69736`: *"Por definicao, pedidos de boletos gerados no site (Admin e
WCS) e com retorno de erro do Bradesco, o responsavel pela insercao do registro nesta tabela sera o ESB. Em caso
de sucesso o ESB nao gravara nada, sendo que o GAN ira realizar o UPDATE nesta tabela."* — ou seja, existe um
caminho de emissão de boleto registrado que **não passa pelo GAN** (fluxo site/Admin/WCS), no qual é o próprio
barramento ESB quem grava a linha inicial em `BOL_REGISTRO`; o GAN só a completa. [INFERÊNCIA — validação
humana] Esse caminho alternativo não foi encontrado no código grepado (fora do escopo dos 4 arquivos e das
libs); presumir que existe fora do GAN (camada ESB/e-commerce).

---

## 3. Retorno bancário e baixa do boleto SEM registro (`retbolbrad.prg`)

### 3.1 Ingestão dos arquivos de retorno

A rotina batch `Retbolbrad()` (`retbolbrad.prg:4`) roda em background (`BackGround("SIM")`) e processa dois
lotes de arquivos, em diretórios diferentes:

- **Bradesco**: `<basepath>/retbolbrad/*` (produção: `/home3/xgan/gan/retbolbrad/`), arquivos com extensão
  `.ret`. Move cada arquivo para a subpasta `proc/` antes de ler. Se já existir um registro em `RETBOLBRAD` com
  o mesmo nome de `ARQUIVO` (índice ordem 1), pula o arquivo com a mensagem interna **"Arquivo ... ja
  processado."** (não reprocessa arquivos repetidos). Só lê linhas cujo **1º caractere é `"1"`** (registro tipo
  "Transação tipo 1" do layout de retorno CNAB/Bradesco). O **código de ocorrência** do retorno está nas
  posições `109-110` da linha; só é aceito se pertencer à lista configurada na régua
  `_BOL_OCORR_NF` (tokenizada por `"_"` — são os códigos de ocorrência do banco que **autorizam a emissão da
  NF**, isto é, que significam "pago"). O valor pago está nas posições `254-266` (`/100`, formato centavos). O
  "cedente/empresa junto ao banco" está nas posições `21-37` e o título (nosso número) nas posições `71-82`.
  Fonte: `retbolbrad.prg:61-93`.
- **Santander**: `<basepath>/retbolbrad/santander/*`, arquivos `.txt`. Só aceita linhas cujo caractere na
  posição 14 é `"T"`, posições `16-17 == "06"` e que **não** contenham a string `"FAST SHOP"` (filtro de
  auto-exclusão de linhas de cabeçalho/identificação do próprio cedente). Valor pago nas posições `78-169`
  (`/100`). Título ("nosso número") obtido por `ValidaTitulo()`, que usa as posições `55-66` do registro se tiver
  ao menos 12 caracteres, senão completa com zeros à esquerda (`StrZero`). Marca `retbolbrad->santander := .t.`.
  Fonte: `retbolbrad.prg:158-274`.

Em ambos os casos, cada linha aceita gera **um novo registro** em `RETBOLBRAD` (`DbAppend`) com
`STATUS := "P"` (pendente), `DATA := Date()` (data de processamento do arquivo, não a data do pagamento no
banco) e `codigo` obtido de `PegaId("RETBOLBRAD")` (sequência própria). Ao final da leitura, o arquivo processado
é renomeado para `<nome>ok` (marca de "consumido").

### 3.2 Reprocessamento de pendências acumuladas

Depois de importar os arquivos novos do dia, a rotina também varre `RETBOLBRAD` por **todo** registro com
`STATUS == "P"` (pendente de ciclos anteriores que falharam) e agrupa por nome de `ARQUIVO`, garantindo que cada
arquivo pendente seja reprocessado uma vez (`retbolbrad.prg:109-152` / `230-254`). Ao final, dispara
`RetBolMailFin(aProcessados)` — e-mail de fechamento — e depois `ProcBoletoSantander()`, que repete todo o ciclo
para os arquivos do Santander.

### 3.3 Máquina de estados de `RETBOLBRAD.STATUS`

| Status | Significado |
|---|---|
| `"P"` | Pendente — aguardando processamento (recém-importado do arquivo do banco, ou reenfileirado após falha) |
| `"*"` | **Em processamento** — trava lógica (não é lock de banco) usada por `procRetBoleto` para impedir que duas instâncias concorrentes processem o mesmo lote de split (pedidos VTEX fracionados); se o processo cair no meio, o registro fica preso em `"*"` e é devolvido para `"P"` na próxima passada (`ganlib2.prg:48827-48832`, `50016-50027`, `50029-50037`) — comentário de correção de bug: *"Ajuste Problem PRB0040550"* (`ganlib2.prg:48879-48884`) evidencia que essa trava já causou processamento duplicado em produção quando duas instâncias concorrentes liam o mesmo pedido de split. |
| `"C"` | Concluído — boleto confirmado (pago e NF emitida, **ou** erro definitivo registrado em `OBS` — o mesmo status `"C"` é usado tanto para sucesso quanto para falha terminal; a distinção só é feita pelo conteúdo de `OBS`). [INFERÊNCIA] Isso implica que a UI (`manbolbrad.prg`) precisa inspecionar o texto de `OBS` para saber se um registro `"C"` foi "OK" ou "erro" — não há um status de erro dedicado. |

### 3.4 `procRetBoleto(pArq, lReproc)` — núcleo do processamento (`ganlib2.prg:48734`)

Processa, para um arquivo `pArq` específico, todos os registros `RETBOLBRAD` com `STATUS='P'` daquele arquivo
(consulta `SELECT SR_RECNO FROM RETBOLBRAD WHERE STATUS='P' AND ARQUIVO=? ORDER BY SR_RECNO`). Roda dentro de um
bloco `try/catch` que, em erro não tratado, grava no `ErrorSys` (viewerror) e loga
`"Erro ao processar boleto - retbolbrad recno: ..."` sem interromper o job (background).

**Etapa 0 — split VTEX**: se o boleto tem `pedvtex` preenchido, `CarregaPedidosSplit()` verifica se aquele
pedido do site foi fracionado (split) em múltiplos pedidos GAN. Três situações:
- `SEM_SPLIT` — 0 ou 1 pedido associado, segue fluxo normal.
- `COM_SPLIT_PEND` — nem todos os pedidos do split já têm registro `RETBOLBRAD`; aguarda ("Aguardando
  recebimento dos Pedidos que compoem o Split").
- `COM_SPLIT_FULL` — todos os pedidos do split já chegaram; processa o lote inteiro atomicamente, marcando todos
  com `STATUS := "*"` antes de iniciar (para não haver processamento parcial concorrente).

**Etapa 0.5 — anti-duplicidade de faturamento**: antes de tudo, se o pedido já está totalmente identificado
(`empresa/filial/pedido/tabela` preenchidos) e **não** é boleto de serviço (`!SERVNF_BO`), verifica
`ValidaPedJafaturado(...)`; se o pedido já foi faturado, marca `STATUS := "C"` direto (sem emitir NF de novo) e
loga em `boleto_fatduplicado`. Fonte: `ganlib2.prg:48838-48848`.

**Etapa 1 — localização e validação do pedido**: via `BscPedBoleto(aTipoServ)` (`ganlib2.prg:50103`, detalhada
na seção 3.5). Se falhar, grava mensagem de erro em `RETBOLBRAD->OBS` e segue para o próximo boleto (`loop`).

**Definição do tipo de pagamento de caixa** (`cTpPgtoBol`), usada tanto para a baixa/retirada quanto para o
lançamento no caixa "virtual" (`ger_cxsimpl`):
- `retbolbrad->santander == .t.` → `"BOL_SANTANDER"`.
- senão, se `substr(empresabco,11,7) == "1061550"` (código do cedente/convênio do site) **ou** o nome do
  arquivo começa com `"vtex_"` → `"BOL_SITE"`.
- senão → `"BOL_LOJA"`.
  Fonte: `ganlib2.prg:48986-48997`, repetido em `49943-49954`.

**Validação de valor — regra central de conciliação**: o valor pago no boleto (`retbolbrad->valorpago`, mais
eventual crédito de `tefsite` — `nTefSite`) deve **bater exatamente** (após `MyRound`/`Round` a 2 casas) com:

```
ValorComEncargos(fcarped->cvrtot, fcarped->cenc_cp, fcarped->cpdt)
+ fcarped->cvrfret + fcarped->cvrseg
+ nValorServ (soma de FRSERV_TMP para os serviços elegíveis na condição "BO")
+ FCARPED->VRDIFAL + FCARPED->FCP_DIFAL
```

Se não bater, gera a mensagem literal: **"Pedido :<tabela><pedido> valor: <valor calculado> valor pago :
<retbolbrad.valorpago>"** e o boleto **não é baixado** (fica com erro em `OBS`, `STATUS:="C"` mas sem NF).
Fonte: `ganlib2.prg:49123-49124`.

Há também uma pré-checagem de que os itens do pedido (`FCARP_CP`, excluindo os bonificados `dcodtrans="BONIF"`)
somam o mesmo valor que o cabeçalho `FCARPED->cvrtot/cenc_cp` — se não bater, o **próprio cabeçalho do pedido é
corrigido silenciosamente** (`Replace fcarped->cvrtot with nValor, fcarped->cenc_cp With nEnc`) antes mesmo de
comparar com o boleto (`ganlib2.prg:49092-49094` e `49120-49121` — comentário do autor: *"Corretor pq tem alguma
porcaria que incrementa o valor do produto bonificado no valor total do pedido"*, revelando um bug conhecido de
cálculo de bonificação que esta rotina corrige defensivamente).

**Dois desfechos possíveis quando o valor bate:**

1. **`retbolbrad->servnf_bo == .t.`** (boleto refere-se a **serviço faturado em nota de saída já emitida**, não
   a um pedido de mercadoria novo): soma o valor dos serviços pendentes de confirmação (`FRSERV_TMP` com
   `gnota_bo=.t., gconf_bo=.t.`) e, se bater com o valor pago, **efetiva os serviços** (`efetiva_serv(...)`) e
   lança o pagamento no caixa (`ger_cxsimpl`), sem gerar NF nova — `STATUS := "C"`, `OBS := "Efetivado
   servicos"`. Dispara e-mail interno **"CONF.PGTO DE SERVICO NA NOTA"** ao grupo de e-mail da loja (ou a
   `"MARIAGB"` hardcoded se `tabela == "92"` — comentário indica que esse hardcode de usuário já foi alvo de
   limpeza em outro ponto do sistema, "SR9226138 - Retirada de Hardcode de usuarios desligados"; aqui ainda não
   foi removido). Fonte: `ganlib2.prg:48957-49049`.

2. **Caso normal (mercadoria)** — validações em cascata antes de poder faturar (qualquer uma delas grava a
   mensagem de erro correspondente e interrompe o processamento daquele boleto):
   - Transportadora do pedido (`fcarped->cretira`) deve estar preenchida — **"Pedido :<tab><ped> sem
     tranpostadora informada."**
   - Transportadora deve existir em `SCADGER` (a menos que seja retirada — `EhRetira`) — **"Transportadora nao
     cadastrada: ..."**
   - Cliente e endereço de entrega devem existir (`SCADGER`, `SCADGERE`) — **"Nao encontrei o cadastro do
     cliente do pedido."** / **"Nao encontrei o cadastro do endereco do cliente do pedido."**
   - CEP do endereço de entrega deve constar na base DNE (`SCADDNE`) — **"CEP do local de entrega (scadgere) nao
     localizado na base DNE do pedido."**
   - Cidade de entrega deve existir em `SCADCID` — **"Nao encontrei a cidade de entrega (...) do cliente do
     pedido."**
   - Se `EhRetira` (retirada em loja): **não gera NF nesse momento** — marca
     `STATUS:="C"`, `OBS := "confirmado automaticamente para a liberacao de NF pelo caixa(RETIRA)"`, grava
     tracking `T00160` e conta o pedido em `nPedidoRetiraOK` (excluído da emissão de NF em lote). A emissão real
     da NF de retirada acontece depois, no caixa/PDV, disparada por outro fluxo. Fonte:
     `ganlib2.prg:49386-49434`.
   - Se não é retirada: valida se o pedido está "packeado" (`PackPed`), decide se precisa emitir "VF" (venda
     faturada, nota completa) versus aguardar (`lEmitirVF`), calcula recálculo de data de entrega/transporte
     (integração com micro-serviço de shipping VTEX — `ConsultaReservaAPI`/`Efetiva_Shipping`, fora do escopo
     deste documento), valida bloqueio de faturamento interestadual (`BloqFatInterest` — **"Faturamento
     interestadual bloqueado: <UF origem>-><UF destino>"**), e por fim **emite a Nota Fiscal**:
     - Vendas normais: `GeraNf(fcarped->cemp, fcarped->cfil, fcarped->cped, fcarped->ctab, "VF"/"XF", ...)`
       (tipo "XF" para presente de lista de casamento — `Ehpresenteador()` — senão "VF").
     - Regime especial de venda por ordem (`ccontrat` começando com `"V.ORDEM"`): `EmiteNotaVO(...)`.
     - Serviço em NF (`ELSE` da checagem `lEmitirVF`): `ImprNF(...)`.
   - Ao emitir a NF com sucesso, o registro `RETBOLBRAD` é atualizado: `STATUS := "C"`, `OBS := " NF:<emp>.<fil>.<num><série> ..."` (concatenação de todas as NFs geradas, útil em split), `FILNF`, `NF`, `SERIE`
     preenchidos com os dados da NF emitida (`ganlib2.prg:49904-49911`). Esse é o vínculo formal
     `RETBOLBRAD → FRSAID` documentado no data-model.

**Etapa 3 — lançamento no caixa "virtual"**: para cada NF gerada (considerando o lote de split), chama
`ger_cxsimpl(cIDTransacao, ..., cTpPgtoBol, ..., retbolbrad->titulo, ...)` — grava o recebimento do boleto como
uma forma de pagamento no fechamento de caixa da filial "00" (caixa virtual/sistema), permitindo que o fluxo
financeiro trate o boleto como qualquer outra forma de pagamento recebida no PDV. Também dispara
`Srv_EfetivaTransferencia` e `efetiva_serv` para os serviços (garantia/seguro) vinculados a cada NF.

### 3.5 `BscPedBoleto(aTipoServ)` — localização do pedido a partir do título do boleto (`ganlib2.prg:50103`)

Função de "casamento" entre o título recebido no arquivo de retorno e o pedido GAN correspondente — a parte mais
heurística de todo o domínio:

- **Arquivos VTEX** (`Left(arquivo,5)=="vtex_"`): usa diretamente `pedterra`/`pedvtex` gravados no boleto,
  completando dados faltantes via `ObtemGrupCotaVTEX`/`ObtemPedidoGanVTEX`/`PegaDadosBoletoVTEX`. Erros: **"Pedido
  VTEX nao integrado"**, **"Pedido Site: ... nao encontrado para confirmacao de pagamento"**, **"Titulo do
  boleto VTEX nao encontrado na base"**.
- **Boletos já com pedido identificado** (`empresa/filial/pedido/tabela` preenchidos): pula a busca.
- **Demais casos** (boleto "solto", sem pedido vinculado ainda): tenta, em ordem:
  1. Verificar se é um pedido antigo do site via `FPEDBOLGER` ordem 2 (`Val(Left(titulo,11))`) combinado com
     `PedidoVTEX(...)`.
  2. `ValidaPedidoSiteBoleto()` + varredura em `TERRALIB` (tabela de carrinho/pedido do site legado — "Terra"),
     tentando casar por `tpedter` com múltiplas variações de string (substring, prefixo `"CH"`, prefixo `"C"`
     com zero-padding, últimos 8 dígitos do título) **e** batendo o valor somado dos itens `ttplib=="P"` mais
     serviços elegíveis contra `retbolbrad->valorpago`. Se nenhuma combinação bater exatamente o valor, assume o
     **primeiro** pedido encontrado como fallback (`ganlib2.prg:50332-50355`) — [INFERÊNCIA] isso é uma
     heurística de última linha que pode atribuir o boleto ao pedido errado quando há ambiguidade de valor;
     merece validação de negócio quanto à taxa de acerto/erro em produção.
  3. Se o título começa com prefixo de Santander (`retbolbrad->SANTANDER`): busca em `FPEDBOLGER` por
     `CNUM_BO` construído a partir de posições fixas do título, tolerando diferença de até `R$ 1,00`
     (`ABS(CVALOR_BO - VALORPAGO) < 1.00`) — tolerância pequena hardcoded, não parametrizada por régua (diferente
     da tolerância de `baixa_bolcomreg.prg`, que é configurável). Há também um laço `FOR H=0 TO 9` que tenta
     recompor o título cortando/testando o último dígito, comentado como necessário para *"pedidos de
     Televendas, para os quais, o sistema corta o ultimo digito no titulo"* — indício de um problema de
     truncamento de dígito específico do canal de televendas.
  4. Fallback final: interpreta o título como número de boleto GAN puro (`Val(SubStr(titulo,3,9))`) e busca
     direto em `FPEDBOLGER`, exigindo bater o valor exato. Erro: **"Boleto GAN numero <n> nao encontrado para
     confirmacao de pagamento"**.
- **Pedido "derrubado" pelo tempo**: se o pedido não for encontrado em `FCARPED` mas existir em `FPEDBOLGER`,
  verifica `LifeTimePedido("BO", tabela, cliente)` (seção 4) contra `Date() - FPEDBOLGER->cPDt`. Se o prazo já
  expirou, mensagem: **"Pedido Tab:<tab> Ped:<ped> Data: <data> nao encontrado pois passou o prazo de <N> dias,
  gere um novo pedido"**; se ainda dentro do prazo (pedido apenas ainda não chegou/não foi digitado de novo):
  **"Pedido Tab:<tab> Ped:<ped> Data: <data> nao encontrado para confirmacao de pagamento"**. **ATENÇÃO — comentário
  do próprio autor no código**: *"ATENCAO: Nao altere estas mensagens pois o manbolbrad.prg se basea nelas"*
  (`ganlib2.prg:49058,50691`) — ou seja, a tela de manutenção manual (`manbolbrad.prg`) faz *parsing de texto*
  dessas mensagens para decidir se mostra a opção de vincular um novo pedido (`<F6>=Vincular Novo Pedido`,
  ver seção 5). **Acoplamento frágil que deve virar um código de erro estruturado na reescrita**, não texto livre.
- **Pedido já faturado por outra filial/processo**: se o pedido já tem `FCPED_AT` (pedido atendido/faturado),
  marca `STATUS:="C"` com erro **"Pedido Tab:<tab> Ped:<ped> ja processado na filial <fil>."** (ou, no caso de
  retirada, `"...ja processado na filial <fil>.(RETIRA)"`).
- **Boleto de pedido VTEX que chegou pelo arquivo do banco (não pelo billing VTEX)**: é rejeitado com
  `STATUS:="C"` e mensagem **"Pedido Tab:<tab> Ped:<ped> e' da VTEX e nao sera proc. via Ret. do Bco."** — regra
  de roteamento: pedidos VTEX só podem ser baixados pelo fluxo de billing VTEX (`arquivo` começando com
  `"vtex_"`), nunca pelo arquivo de retorno bancário genérico. Fonte: `ganlib2.prg:50624-50636`.

### 3.6 `RetBolMailFin(pProcessados, pUsers)` — relatório/e-mail de fechamento (`ganlib2.prg:50767`)

Para cada arquivo processado, percorre novamente os registros `RETBOLBRAD` daquele arquivo e monta um relatório
texto: `"OK.Pedido:<emp>.<fil>.<tab>.<ped> Nota :<filnf>.<nf> [RETIRA]"` para sucesso, ou
`"ER.Pedido:<emp>.<fil>.<tab>.<ped> Erro :<obs>"` / `"ER.Titulo:<titulo> Erro :<obs>"` para falha — inclui
detecção especial de **prováveis duplicidades** (quando `OBS` contém tanto `"Pedido Tab:"` quanto `"ja
processado na filial"`, novamente um parsing de texto de mensagem de erro). Ao final, soma totais de processados
vs. falhados (quantidade e valor) e envia e-mail com assunto **"RETORNO BOLETO BRADESCO"** (mesmo assunto
independente de ser retorno Bradesco ou Santander) para a lista configurada na régua `_RETBOLMAILFIN`, ou, fora
de produção, para `operdevti@fastshop.com.br` com prefixo **"EMAIL DE TESTE-"**.

---

## 4. `LifeTimePedido(cCpgto, cTabela, cCodCli, nPrazo)` — prazo de validade do pedido de boleto (`ganlib2.prg:75686`)

Determina quantos dias um pedido pendente de pagamento por boleto pode ficar "vivo" no sistema antes de ser
considerado expirado (e "derrubado" — presumivelmente por outra rotina batch de expiração de pedidos, fora do
escopo lido). Regra:
- Prazo padrão: **6 dias**.
- Se `cCpgto == "BO"`:
  - Se a tabela de venda está nas réguas `_BOL_VENC_CORP` ou `_TABCORP2` **e** o cliente é pessoa jurídica:
    prazo = `FDataBoleto(cTabela) + 6`.
  - Senão, se foi passado um `nPrazo` explícito (>0): prazo = `nPrazo + 5`.
  - Senão: mantém os 6 dias padrão.
- Se `cCpgto != "BO"` e `cTabela == "61"`: prazo = **90 dias** (regra sem relação com boleto, aproveitando a
  mesma função para outro canal/tabela — [INFERÊNCIA] tabela "61" não identificada no escopo lido).

Essa mesma função é usada tanto em `procRetBoleto`/`BscPedBoleto` (decidir a mensagem de erro ao não achar o
pedido) quanto em `manbolbrad.prg` (decidir se permite vincular manualmente um novo pedido a um boleto órfão —
seção 5.2).

---

## 5. Manutenção manual de boletos (`manbolbrad.prg`)

Tela de manutenção (browse `dbedit`) sobre a tabela `RETBOLBRAD`, usada pelo time de operações/suporte para
tratar pendências que o processamento automático (`procRetBoleto`) não resolveu.

### 5.1 Controle de acesso

Reprocessamento manual só é permitido a quem estiver em uma das três listas configuradas por régua:
`myat(usuario, regua("_desenv"))` (desenvolvedores), `regua("_DBFRETBOLBRAD")` (usuários autorizados
genéricos) ou `regua("_BCOBOLBRAD" + right(empresabco,7))` (autorização **por convênio bancário específico** —
o nome da régua é montado dinamicamente concatenando o código do cedente aos últimos 7 dígitos de
`empresabco`). Sem permissão: **"Seu perfil de acesso, nao permite fazer manutencao de boletos...!"**
(`manbolbrad.prg:151-154,211`).

### 5.2 Reprocessamento (tecla ENTER)

Duas modalidades, dependendo de permissão adicional (`_desenv` ou `_DBFRETBOLBRAD2`):
- **Reprocessar TODAS as pendências** (`STATUS='P'` em toda a tabela) — pede confirmação **"Deseja reprocessar
  todas as pendencias ?"**.
- **Reprocessar apenas o arquivo do registro selecionado** — pede confirmação **"Deseja reprocessar o arquivo
  <arquivo> ?"**.

Em ambos os casos, chama `procRetBoleto(arquivo)` para cada arquivo distinto identificado, depois
`RetBolMailFin(aProcessados, aUsers)` (envia o e-mail de fechamento **apenas para o usuário que disparou o
reprocesso manual**, via `aUsers`), e por fim `AtualizaTmpRetBolBrad()` — realiza um `DELETE` + reimportação do
recorte temporário `XRETBOLBRAD` (view local em DBF, usada só para exibição em tela — a tabela Oracle real
`RETBOLBRAD` já foi atualizada por `procRetBoleto`).

### 5.3 Vínculo manual de um novo pedido a um boleto órfão (tecla F6, `AlteraPedidoManBolBrad`)

Disponível **somente** quando o registro exibido tem, simultaneamente: (a) `OBS` contendo tanto `"Pedido Tab:"`
quanto `" nao encontrado "` (a mesma mensagem de erro literal de `BscPedBoleto`/`procRetBoleto` — de novo,
parsing de texto acoplando UI a mensagens de erro internas), (b) `FILNF`, `NF` e `SERIE` vazios (nenhuma NF já
emitida para esse boleto), e (c) `STATUS == "P"`.

Fluxo:
1. Verifica se o pedido **original** (o que estava gravado no boleto antes de errar) ainda existe em
   `FPEDBOLGER`; se existir, calcula `LifeTimePedido("BO", tabela, cliente)` e só permite vincular um pedido novo
   se **já passou** esse prazo (`(Date()-fpedbolger->cPDt) > nLifeTime`) — proteção para não permitir re-vínculo
   manual enquanto o pedido original pode ainda "aparecer" naturalmente. Mensagem quando ainda dentro do prazo:
   **"Nao podera vincular um novo pedido a este item ^pois o pedido nao passou do prazo de <N> dias!^Verifique
   com o CPD!"**.
2. Solicita a nova chave (`empresa.filial.tabela.pedido`) via máscara `9.!!.!!.9999999`, validando:
   - Não pode ter espaços em branco: **"Nao pode haver espacos em branco redigite..."**.
   - O novo pedido deve existir em `FCARPED` (ordem 1) — **"Pedido nao encontrado!"**.
   - A condição de pagamento do novo pedido (`fcarped->ccpgto`) deve estar na lista
     `regua("_PendCPgt") + "FB_VL"` — **"Pedido com condicao de pgto invalida: <ccpgto>"**.
   - O novo pedido não pode já estar vinculado a **outro** boleto (`RETBOLBRAD` ordem 3,
     `empresa+filial+pedido+tabela`) — **"Este Pedido ja esta vinculado a outro boleto!"**.
   - O valor do boleto (`retbolbrad->valorpago`) deve bater **exatamente** com
     `ValorComEncargos(cvrtot,cenc_cp,cpdt) + cvrseg + cvrfret` do novo pedido — **"O Valor total do pedido
     devera ser igual ao valor do boleto!"**.
   - Se o boleto original já tinha um cliente identificado (via `FPEDBOLGER`), o novo pedido deve ser do
     **mesmo cliente** — **"O Pedido deve pertencer ao cliente <cliente>!"**.
3. Grava um **log de auditoria completo da alteração** na tabela `LOG_RETBOL` (`DE_EMP/DE_FIL/DE_PED/DE_TAB` =
   chave antiga, `PARA_EMP/PARA_FIL/PARA_PED/PARA_TAB` = chave nova, `USUARIO`, `DATA`) — tabela não presente no
   data-model consolidado; [INFERÊNCIA] campos reconstruídos apenas pelo `Replace`/`DbAppend` visto aqui.
4. Atualiza `RETBOLBRAD->Empresa/Filial/Pedido/Tabela` para os novos valores e limpa `Obs`, e também chama
   `GravaLogPedBol("P", ...)` no pedido novo (registra o vínculo do lado de `FPEDBOLGER` também).
5. Ao final, roda `./verfatcx.xhb` (script externo de faturamento de caixa) para tentar efetivar imediatamente.

### 5.4 Pesquisa de título (F7 / F8)

- **F7** — pesquisa padrão por número de título completo (`XRETBOLBRAD` ordem 5, campo `TITULO`, com dígito
  verificador). Erro: **"Titulo nao encontrado!!!"**.
- **F8** — pesquisa alternativa "sem dígito", com aviso explícito: **"ATENCAO! Utilize esta opcao para pesquisar
  titulo do BRADESCO^atraves do NUMERO GAN sem o digito verificador gerado^pelo banco."** — criada porque, "após
  01/01/23", o relatório do Bradesco **deixou de indicar o dígito verificador** (comentário de código,
  `manbolbrad.prg:423`), quebrando a pesquisa padrão para títulos gerados após essa data. Usa `TITULO LIKE
  '<prefixo>%'` no Oracle; se achar mais de um resultado, lista todos (`titulo + valor + data`) num alerta antes
  de posicionar no primeiro. Erro: **"Titulo nao localizado!"**.

---

## 6. Vínculo manual avulso de pedido a boleto (`bolbrad_pedido.prg`)

Utilitário de tela isolado (fora do browse principal), aparentemente uma versão mais simples/antiga do F6 de
`manbolbrad.prg` (não referencia `LifeTimePedido`, não grava `LOG_RETBOL`, não valida cliente):

1. Recebe filial + tabela + pedido; busca em `RETBOLBRAD` (ordem 3: `empresa("1" fixo) + filial + pedido(7) +
   tabela`).
2. **Bloqueio específico para VTEX**: se `PedidoVTEX(empresa,filial,pedido,tabela)` for verdadeiro, recusa a
   alteração — **"Pedido e' VTEX.^Nao podera ser alterado!"** — reforça a regra de que pedidos VTEX têm fluxo de
   baixa próprio e não devem ser manipulados manualmente por aqui.
3. Caso contrário, mostra data/título/valor do boleto atual e pede a nova filial/tabela/pedido; valida que o
   novo pedido existe em `FCARPED` (senão **"Pedido novo não encontrado..."**); confirma
   (**"Confirma vinculo novo?"**) e grava `FILIAL/PEDIDO/TABELA` novos, limpa `OBS`, e **força `STATUS := "P"`**
   (reenfileira para reprocessamento automático — diferente do F6 de `manbolbrad.prg`, que deixa o
   reprocessamento a cargo do próximo ciclo batch sem alterar `STATUS` explicitamente, já que já estava `"P"`).

[INFERÊNCIA] Como este programa não faz nenhuma validação de valor/cliente nem grava log de auditoria, é provável
que seja uma versão de manutenção mais antiga/restrita a poucos usuários técnicos (não parametriza permissão por
régua como `manbolbrad.prg` faz) — **recomenda-se confirmar com o time de negócio se `bolbrad_pedido.prg` ainda
está em uso ou se foi substituído pelo F6 de `manbolbrad.prg`** antes de portar ambos para o sistema novo.

---

## 7. Baixa da Cobrança Escritural / boleto COM registro (`baixa_bolcomreg.prg`)

Job batch (`baixa_bolcomreg.xhb`, protegido por `IsRunning()` para não rodar duas instâncias simultâneas) que lê
arquivos gerados pelo **SAP** (interface SAP × GAN, PPM 1014, transação `ZFI078` do lado SAP) confirmando a
baixa de cobrança escritural — isto é, a liquidação de boletos **registrados** e também de outros documentos
cobrados via cobrança escritural (devoluções e notas de serviço). Cabeçalho do arquivo-fonte credita a autoria a
Edimilson Novaes Bomfim (08/2012), com ajuste relevante de Paulo Casson em 16/09/2022 para também tratar baixa
de NFs de Serviço e Devolução — ou seja, o escopo deste job **não é só boleto de venda**, mas qualquer título
cobrado via cobrança escritural.

### 7.1 Diretórios e nomenclatura

- `r3/cobrancaescritural/out/*.txt` — arquivos novos vindos do SAP, nome obrigatoriamente iniciado por
  `"ce_baixa_"` (senão entra na lista de problemas: **"Arquivo: <nome> esta com o nome fora do padrao."**).
- `r3/cobrancaescritural/log/*.err` — arquivos que falharam em execuções anteriores e são **reprocessados a cada
  rodada** (sem a mesma exigência de prefixo de nome).
- Arquivos processados sem erro em `log/*.err` são apagados (`FErase`); arquivos de `out/*.txt` são movidos para
  `process/` independentemente do resultado.

### 7.2 Formato de linha e roteamento por prefixo

Cada linha deve começar com um dos três prefixos `"NS"`, `"NE"` ou `"SR"` (validado com **"Conteudo do arquivo
fora do padrao especificado, as duas primeiras posicoes diferente de NS,NE,SR na linha Nr.:<n>"**), campos
separados por `;`:

| Prefixo | Significado | Tabela de origem da NF | Layout de campos-chave na linha |
|---|---|---|---|
| `NS` | Baixa de **venda normal** (Nota Fiscal de saída) | `FRSAID` (`RetornaChaveNF`: `empresa+filial+NF(6)+série`, posições 3/4/6/12 do 1º token) | `RINSTR := 'COBRANCA BANCARIA'` |
| `NE` | Baixa de **devolução** | `ERENT` (posições 3/5/14 do 1º token, NF em 9 dígitos) | `RINSTR := 'BAIXA DE DEVOLUCAO'` |
| `SR` | Baixa de **serviço** (Nota Fiscal de Serviço) | `FNFSERV` (mesmo layout de posições que `NE`) | `RINSTR := 'BAIXA DE SERVICO'` |

Campos comuns após o token de chave: data de pagamento (posição 2), data de vencimento (posição 3), valor pago
(posição 4, convertido de formato `1.234,56` para número por `Conv_valor`). Fonte: `RetornaChaveNF`
(`baixa_bolcomreg.prg:307-337`).

### 7.3 Validações de conteúdo (`ValidaDadosNF`)

Cada linha é validada campo a campo antes de tentar a baixa; qualquer falha grava uma linha no relatório de
inconsistências (`aBolProblem`) com o texto exato do problema e impede a baixa daquela linha:
- **"Nao informado campo data de vencimento para baixa no contas a receber"**
- **"Nao informado campo valor pago para baixa no contas a receber"**
- **"Valor pago informado: ... fora do especificado para baixa no contas a receber."** (quando o arquivo tem
  menos de 4 colunas)
- **"nao informado campo data de pagamento para baixa no contas a receber."**
- **"nao informado campo empresa para baixa no contas a receber."**
- **"nao informado campo filial para baixa no contas a receber."**
- **"nao informado campo numero NF para baixa no contas a receber."**
- **"nao informado campo serie para baixa no contas a receber."**

### 7.4 Localização e baixa do título (`ValidaDados_tcrec`)

1. Localiza a NF de origem na tabela correspondente ao prefixo (`FRSAID`/`ERENT`/`FNFSERV`); se não achar:
   **"Nota Fiscal nao encontrada para baixa. Empresa: ... Filial: ... NF: ... Serie: ..."**.
2. Localiza o título em **`TCREC`** (Contas a Receber) cruzando `REMP/RFIL/RDOCNUM/RSERIE` **+ pedido + tabela +
   tipo de documento** (para `NS`) ou apenas **+ tipo de documento** (para `NE`/`SR`), com **tolerância de ±5
   dias** na data de vencimento (`hTCREC:RDTVENC >= dDtVencTo-5 .and. <= dDtVencTo+5`) — flexibilidade adicionada
   porque o vencimento no SAP pode não bater exatamente com o gravado no GAN. Se não achar título compatível:
   **"Nao encontrado o contas a receber para Baixa! Contas a Receber. Pedido: ... Tabela: ... Tipo: ... Empresa:
   ... Filial: ... NF: ... Serie: ..."**.
3. **Consistência de valor com tolerância configurável**: se o valor do título (`tcrec->rval`) for **maior** que
   o valor pago informado pelo SAP, e a diferença absoluta exceder a tolerância
   `Round(nVlPgto * (nPercQuebra/100), 2)` — onde `nPercQuebra` vem da régua `_TOLER_BX_BOLCOMREG` — a baixa é
   recusada: **"Valor a ser pago: R$ ... difere do valor pago: R$ ... para ser dado baixa. Empresa: ... Filial:
   ... NF: ... Serie: ..."**. Ou seja, é permitida uma baixa **parcial dentro da tolerância** (ex.: pequena
   diferença de arredondamento/quebra de boleto), mas não uma diferença maior.
4. **Título já baixado**: se `tcrec->rbaix` já é verdadeiro, só é aceito como "OK" (idempotente) se
   `tcrec->rdtpgto >= dDtPgto` (a baixa já registrada é igual ou mais recente que a que o SAP está mandando agora
   — evita retroceder a data de pagamento); senão, gera erro: **"Ja baixada no contas a receber. Empresa: ...
   Filial: ... NF: ... Serie: ..."**.
5. **Efetivação da baixa** (só quando `!tcrec->rbaix`): `RLOCK` no título e grava
   `RDTPGTO := dDtPgto`, `RVALPG := TCREC->RVAL` (**nota: grava o valor do próprio título, não o valor pago
   informado pelo arquivo do SAP** — mesmo que a baixa tenha passado pela tolerância de diferença, o valor
   baixado registrado é sempre o valor cheio do título, não o valor efetivamente recebido — [INFERÊNCIA
   confirmada pelo código, `baixa_bolcomreg.prg:163`, comentário do próprio autor mostra que isso já foi mudado
   de `nVlPgto` para `Tcrec->rval`: `Tcrec->rvalpg := Tcrec->rval //nVlPgto // Cleber La Luna - CR3700 -
   24/06/2013` — **decisão deliberada, não bug**, mas merece confirmação de negócio se é o comportamento
   correto ao portar), `RBAIX := .t.`, `RUSERBX := 'SISTEMA'`, `RDOCBCO := 'SISTEMA'`, `RDT_BX := Date()`, e o
   texto de `RINSTR` conforme o prefixo (tabela da seção 7.2).

### 7.5 Relatório de inconsistências

Ao final do job, se `aBolProblem` (lista de linhas com problema, de qualquer tipo) não estiver vazia, gera um
CSV (`e_bolcomreg<AAMMDD>.csv`) com cabeçalho **"Empresa;Filial;Nota Fiscal;Serie;Data de Vencimento;Data de
Pagamento;Valor Pago;Ocorrencia"**, separando primeiro os problemas "de linha completa" (com todos os campos
preenchidos) e depois outras ocorrências de discrepância (linha em branco nos campos + só a mensagem). Envia por
e-mail (assunto **"Erros de ocorrencia no processamento automatico da cobrança Escritural"**) para a lista da
régua `_EMAIL_BOLCOMREG` (sufixo `@fastshop.com.br`), ou, fora de produção, apenas para
`mcortezi@fastshop.com.br` com prefixo **"- Teste"** no assunto. Ao final, sempre chama `gravajob("baixa_bolcomreg")`
(marca de execução do job, para monitoramento de jobs batch).

---

## 8. Tabela `BOL_REGISTRO` — achado novo, fora do escopo original documentado

Não constava no levantamento de dados da Fase 1 (`08-financeiro-boletos-pagar-ocorrencias.md`), mas é
central para o fluxo de boleto **com registro** (seção 2). Reconstrução parcial de campos, só pelos `INSERT`/
`UPDATE`/`SELECT` vistos em `ganlib4.prg` (não há `DbStruct`/DDL disponível — todos os campos abaixo são
[INFERÊNCIA] de tipo/tamanho):

| Campo | Uso observado |
|---|---|
| `empresa`, `filial`, `pedido`, `tabela` | Chave do pedido de origem (mesma chave de `FCARPED`) |
| `tipo_venda` | `"P"` (pedido) ou `"N"` (serviço lançado na nota) — permite reemissão do mesmo pedido em contextos diferentes |
| `num_boleto` | Número do boleto (nosso número), chave usada nas consultas de retorno/e-mail |
| `valor_total` | Valor total do boleto no momento da emissão |
| `url_banco` | URL de acesso ao boleto retornada pelo banco/ESB |
| `linha_dig` | Linha digitável formatada |
| `cod_retorno`, `msg_retorno` | Código e mensagem de status retornados pelo banco/ESB na resposta |
| `data_ret`, `hora_ret` | Data/hora da resposta |
| `msg_origem` | JSON de request enviado (até 1000 caracteres, para auditoria) |

Recomenda-se, na reimplementação, tratar `BOL_REGISTRO` como uma tabela de primeira classe do domínio de boleto
registrado, com DDL formal a ser levantado em ambiente de produção (`DESCRIBE bol_registro` no Oracle) antes de
migrar.

---

## 9. Pontos que exigem validação humana antes de virar código

1. **Duplo vocabulário de "status concluído"** (`RETBOLBRAD.STATUS == "C"` para sucesso *e* para erro terminal,
   distinguido só pelo texto de `OBS`) é uma dívida técnica que deve virar um enum explícito
   (`PENDENTE / EM_PROCESSAMENTO / PAGO_NF_EMITIDA / ERRO_DEFINITIVO / SPLIT_PENDENTE`, por exemplo) no sistema
   novo — não replicar o parsing de texto que `manbolbrad.prg` faz sobre `OBS` para decidir comportamento de UI
   (seção 3.3 e 5.3).
2. **Mensagens de erro como contrato implícito entre `ganlib2.prg` e `manbolbrad.prg`** (comentário explícito
   "ATENCAO: Nao altere estas mensagens") — na reescrita, isso deve virar um código de erro estruturado
   (ex.: `PEDIDO_EXPIRADO` vs `PEDIDO_NAO_ENCONTRADO`), não texto livre interpolado.
3. **Tolerância de valor divergente entre os dois fluxos de baixa**: boleto sem registro (via `BscPedBoleto`)
   exige batida **exata** de valor (exceto o caso específico do Santander/`FPEDBOLGER`, tolerância fixa de
   R$1,00); já a cobrança escritural (`baixa_bolcomreg.prg`) usa uma tolerância percentual configurável por régua
   (`_TOLER_BX_BOLCOMREG`). Confirmar com o time financeiro se essa assimetria é intencional (naturezas de
   pagamento diferentes) ou uma divergência histórica que deveria ser unificada no sistema novo.
4. **Necessidade de confirmar o schema de `BOL_REGISTRO`** em produção (seção 8) — nenhum DDL foi encontrado no
   código-fonte grepado.
5. **`bolbrad_pedido.prg` pode estar obsoleto/substituído** pelo F6 de `manbolbrad.prg` (seção 6) — confirmar uso
   real em produção antes de portar as duas telas.
6. **Escopo real da restrição "não misturar Cobrança Escritural com outra forma de pagamento"** — confirmar se
   é restrita à tabela Fast Life (`F7`/`FL`) ou se deveria valer para todo boleto registrado, independente de
   canal (seção "Descoberta central").
7. **Responsabilidade dividida GAN/ESB na emissão do boleto registrado para pedidos de site/Admin/WCS**
   (seção 2.3) — mapear com o time de integração/e-commerce o componente ESB responsável pela gravação inicial
   em `BOL_REGISTRO` nesses casos, hoje totalmente fora do código-fonte GAN.
8. **Regra de correção silenciosa de `FCARPED->cvrtot/cenc_cp`** dentro de `procRetBoleto` (seção 3.4) — validar
   se, no sistema novo, faz sentido que a rotina de baixa de boleto also corrija dados do pedido "de passagem";
   isso mistura duas responsabilidades (conciliação financeira e integridade de pedido) que merecem ficar
   separadas na reimplementação.
9. **Uso do último valor de `RETBOLBRAD->STATUS == "*"` como lock lógico sem expiração automática garantida**
   (seção 3.3) — o histórico de bug (`PRB0040550`) mostra que esse mecanismo já falhou sob concorrência; no
   sistema novo, preferir lock transacional real (ex.: `SELECT ... FOR UPDATE` / lock otimista com versão) em vez
   de um campo de status "emprestado" como semáforo.

---

## 10. Índice de fontes por rotina

| Rotina | Arquivo | Linhas |
|---|---|---|
| `Retbolbrad()` (Bradesco) | `retbolbrad.prg` | 4-157 |
| `ProcBoletoSantander()` | `retbolbrad.prg` | 158-274 |
| `manbolbrad()` / `dbfRetBolBrad()` | `manbolbrad.prg` | 5-242 |
| `AlteraPedidoManBolBrad()` | `manbolbrad.prg` | 247-384 |
| `PesqTitulo()` | `manbolbrad.prg` | 392-466 |
| `AtualizaTmpRetBolBrad()` | `manbolbrad.prg` | 471-519 |
| `bolbrad_pedido()` | `bolbrad_pedido.prg` | 1-75 |
| `main()` (baixa cobrança escritural) | `baixa_bolcomreg.prg` | 27-262 |
| `RetornaChaveNF`, `ValidaDadosNF`, `ValidaDados_tcrec` | `baixa_bolcomreg.prg` | 307-627 |
| `procRetBoleto` | `ganlib2.prg` | 48734-50102 |
| `BscPedBoleto` | `ganlib2.prg` | 50103-50766 |
| `RetBolMailFin` | `ganlib2.prg` | 50767-51046 |
| `LifeTimePedido` | `ganlib2.prg` | 75686-75724 |
| `GravaLogPedBol` | `ganlib2.prg` | 75743-75863 |
| `ParamHabilitado` | `ganlib4.prg` | 69106-69136 |
| `GeraBolRegistrado` | `ganlib4.prg` | 69140-69162 |
| `EnvBoletoRegistrado` | `ganlib4.prg` | 69167-69357 |
| `RetValorBoleto` | `ganlib4.prg` | 69361-69511 |
| `IdNumBoleto` | `ganlib4.prg` | 69514-69555 |
| `PedidoBolReg` | `ganlib4.prg` | 69558-69609 |
| `AtualizaTabelaBolReg` | `ganlib4.prg` | 69731-69758 |
| `BolEnviaEmail` | `ganlib4.prg` | 69761-69904 |
| `AdicionaFPOcorr` | `ganlib4.prg` | 69907-69986 |
| `InsereRegistroBolReg` | `ganlib4.prg` | 69989+ |
| `GeraBolRegistro` (static) | `ganlib4.prg` | 70119-70459 |
| `RetBolBanco` | `ganlib5.prg` | 26707-26746 |
| Restrição de mistura de forma de pagamento (Cobrança Escritural) | `ganlib1.prg` | 3653-3687 |
| Textos "BOLETO SEM REGISTRO" / bancos 8, 15, 45 | `ganlib2.prg` | 34217-34237 |
| Constantes `BOL_SANTANDER`/`BOL_SITE`/`BOL_LOJA` (caixa) | `ganlib2.prg` | 40282-40294 |
