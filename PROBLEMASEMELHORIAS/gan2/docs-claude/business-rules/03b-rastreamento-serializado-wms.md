# Regras de Negócio — Rastreamento Serializado (Hexa/IMEI) e WMS (Separação/Romaneio)

> Sistema GAN (xHarbour/Harbour sobre AIX, banco Oracle). Documento reconstruído por engenharia
> reversa do código-fonte (`*.prg`, raiz `PROBLEMASEMELHORIAS/gan2`), lendo o corpo real das
> funções (não apenas uso de campos). Segue o formato e padrão de qualidade de
> [00-cadastros-indice.md](00-cadastros-indice.md) (piloto aprovado da Fase 2) e usa como base de
> dados o modelo já documentado em
> [../data-model/04-estoque-movimentacao-wms.md](../data-model/04-estoque-movimentacao-wms.md)
> (seções `HEX_EST`, `HEX_RES`, `HEX_CP`, `WMSPREROM`, `WMSPREROMCP`, `WMSPREROMNF`).
>
> Arquivos lidos integralmente (ou quase integralmente): `hex_res.prg` (2938 linhas),
> `hex_res_wms.prg` (2083 linhas), `hexa_nf.prg` (99 linhas), `lib_hexa.prg` (515 linhas),
> `cor_preromwms.prg` (522 linhas), `api-m1.prg` (899 linhas), `m1_return_enabledevice.prg`
> (576 linhas). Para `gan_wms.prg` (5263 linhas) e `lib_wms.prg` (14727 linhas), foi feito
> levantamento de todas as declarações `Function`/`Procedure` seguido de leitura do corpo completo
> das funções centrais ao domínio (as ~15 funções `WCS_*`/`Wms_*`/`validaImeiOfRom_Wms` que tratam
> hexa/romaneio). Para `ganlib1.prg`–`ganlib6.prg` (60-90 mil linhas cada), foi feito grep de
> `FUNCTION`/`STATIC FUNCTION` filtrando por `hexa`/`imei`/`wms`/`rom`, e leitura completa do corpo
> das funções centrais (`gravarHexa`, `capturahexa`, `ValidarHexa`, `PedidoTemHexaPendente`,
> `ValidaHexaPendente`, `EhRetira`). `lib_m1.prg` (14056 linhas) foi varrido por grep para
> confirmar os pontos de interseção com hexa/IMEI listados aqui; o restante do arquivo (cálculo de
> subsídio, conciliação financeira com a operadora) está fora do escopo deste documento.
>
> Toda regra cita a fonte (`arquivo.prg:linha` ou nome da função). Tudo que é dedução sem
> confirmação explícita no código está marcado **[INFERÊNCIA]**. Mensagens de erro/alerta são
> citadas literalmente sempre que possível, por revelarem a regra de negócio exata na própria
> interface do sistema.

## ⚠️ Achados que exigem validação humana antes de reescrita

1. **A validação dupla de IMEI na oficialização do romaneio WMS está comentada/desativada no
   código atual.** `Wms_oficializa_romaneio()` (`lib_wms.prg:10961-11032`) tem a linha
   `//validaImeiOfRom_Wms(nEmpresa, cFilial, nPreRom, aResultImei)` comentada
   (`lib_wms.prg:10986`), com o comentário de contexto `//WMS - RFS1567 - CHAMADA DE FUNÇÃO DE
   VALIDAÇÃO DE IMEI PARA ROMANEIOS COM NOTAS TIPO TS` logo acima (`lib_wms.prg:10985`). A função
   `validaImeiOfRom_Wms` **é** chamada ativamente, mas apenas a partir do fluxo de integração em
   tempo real `WCS_CheckImei`/`wms_ConfirmImei` (`lib_wms.prg:13878`) e de uma tela manual em
   `gan_1.prg:48894`. É preciso confirmar com o time se a checagem síncrona (RI13/RI14, ver seção
   [Checagem de IMEI em tempo real via WMS](#checagem-de-imei-em-tempo-real-durante-a-separação-wms-ri13ri14))
   é hoje o único ponto de bloqueio real, ou se a ausência da chamada em
   `Wms_oficializa_romaneio` é uma lacuna que permite oficializar um romaneio com IMEI divergente
   quando a checagem em tempo real não ocorreu (ex.: coletor offline, filial que não usa RI13).
2. **Duas tabelas de reserva coexistem para o mesmo conceito**: `ESTOQRES` (reserva agregada por
   quantidade) e `HEX_RES` (reserva granular por unidade serializada) — ver
   [data-model/04](../data-model/04-estoque-movimentacao-wms.md#hex_res). O vínculo entre pedido e
   hexa passa por `HEX_RES→HEX_EST` (por `RHEX`/`EHEX`), não há uma FK direta de `ESTOQRES` para
   `HEX_RES`; a consistência entre as duas é mantida por lógica de aplicação espalhada em várias
   rotinas (`gravarHexa`, `ValidaHexaPendente`, `PedidoTemHexaPendente`), não por constraint de
   banco. Um sistema novo deveria decidir se unifica isso num único modelo de reserva.
3. **`HEX_EST` não tem chave primária de negócio clara documentada em comentário para vários
   índices** (índices 01 e 06, ver data-model). O ciclo de vida observado usa `EHEX` (índice 03)
   como identificador de fato da unidade física, mas o registro é **mutável** — os mesmos campos
   (`ETAB`, `EPED`, `ESERIE`, `ENFV`, `EDTNFV`, `EICCID`) são reescritos a cada vínculo/desvínculo a
   um pedido/NF ao longo da vida do produto (entrada → reserva → venda → eventual devolução →
   nova venda). Isto significa que **não existe histórico nativo de vínculos anteriores** no
   próprio `HEX_EST` — quem quiser auditoria completa do histórico de um IMEI precisa reconstruir a
   partir de `EMOVIMTO`/logs (`LogTxt` em `lib_hexa.prg`), não do estado atual da tabela. Avaliar
   se o sistema novo precisa de uma tabela de histórico append-only.
4. **`lib_hexa.prg` é uma rotina de "correção/liberação" que roda via CRON** (comentário explícito
   `// ATENCAO: Nao esquecer de compilar o lib_hexa_cron.bc, pois este é chamado pelo CRON` —
   `lib_hexa.prg:20-21`) e desfaz vínculos hexa↔pedido quando o pedido foi cancelado ou a NF de
   venda foi cancelada, **silenciosamente reescrevendo `HEX_EST`** fora do fluxo transacional
   normal de venda. Isso indica que o vínculo hexa↔pedido pode ficar "preso" (órfão) como
   consequência normal de operação (cancelamento de pedido não desvincula o hexa imediatamente) e
   depende de um job assíncrono para ser corrigido. Um sistema novo deveria fazer esse desvínculo
   de forma síncrona/transacional no cancelamento do pedido, eliminando a necessidade do job de
   correção — mas isso precisa validação de negócio (pode haver motivo operacional para o atraso
   proposital, ex.: janela de troca de ideia do cliente).
5. **Divergência de mensagem/campo**: a mensagem de bloqueio de captura quando `hex_est->edanif`
   está preenchido é `"1.Codigo hexadecimal nao esta disponivel na Rua A."` (`ganlib1.prg:44962`),
   mas o campo em si (`EDANIF`) é documentado no modelo de dados como análogo a
   `ESTOQ.EDANIF` = "rua D" (Depósito/Danificado) — ver
   [data-model/04](../data-model/04-estoque-movimentacao-wms.md#estoq). A mensagem de tela cita
   "Rua A", o que pode ser um erro de copy/paste histórico do desenvolvedor ou uma nomenclatura de
   rua diferente específica para hexas. **[INFERÊNCIA]** — precisa confirmação com o time de
   operação de CD antes de nomear o conceito equivalente no sistema novo.
6. **`Wms_Retorno_Carga()`** (`lib_wms.prg:60-306`), que monta a lista de hexas capturados no
   recebimento de carga a partir de `INTERF03ESBGAN_DET` (retorno do WMS), **não tem nenhum
   chamador ativo localizado no código varrido** (grep no projeto inteiro só encontra a própria
   declaração e sua função auxiliar `ProcessaDETENTLIB_Wms_Retorno_Carga`). Pode ser código morto,
   função chamada por um ponto de entrada fora do escopo desta leitura (ex.: menu direto,
   `.bc`/binário separado), ou feature substituída por outro fluxo. **[INFERÊNCIA]** — precisa
   confirmação antes de decidir se essa lógica de recebimento com hexa deve ser portada.

---

## O que é "hexadecimal" no GAN

No GAN, "hexadecimal" (abreviado `hexa` nas variáveis e comentários, também chamado de
"código hexadecimal"/"IMEI" de forma intercambiável no código) é o **número de série único de uma
unidade física de produto serializado** — na prática, essencialmente aparelhos celulares/tablets
(IMEI) e, por extensão, chips (ICCID) e outros itens eletrônicos configurados para exigir captura
de série. O nome "hexadecimal" vem de uma conversão de base explícita no próprio código: o valor
lido do leitor pode chegar em formato decimal (ESN, 11 dígitos) e é convertido para base 16, ou
chega em base 16 e é convertido para decimal para guardar as duas representações
(`ganlib1.prg:44899-44912`, função `gravarHexa`):

```
if len(alltrim(cHexadecimal))=11
   nDecimal := cHexadecimal
   if mat->mtipcap<>"I"
      cHexadecimal := convBase(left(nDecimal,3),10,16)+ConvBase(substr(nDecimal,4),10,16)
   endif
elseif !empty(cHexadecimal)
   nDecimal := convBase(left(cHexadecimal,2),16,10)+ConvBase(substr(cHexadecimal,3),16,10)
endif
```

O parâmetro de sistema (`regua`) `_hexa` guarda a lista de códigos curtos de produto (`MAT->MPROD`)
que exigem captura de número de série; a função central de validação é `ValidarHexa()`
(`ganlib1.prg:44704-44718`):

```
Function ValidarHexa(pCodigo)
...
If mat->( DbSetOrder(1), DbSeek( PadR(pCodigo,14) ) )
   lRetorno := at(mat->mprod,regua("_hexa"))>0
EndIf
```

Ou seja: **"produto exige hexa" é uma regra de parâmetro/configuração**, não um flag de campo do
cadastro do produto (`MAT`) — o campo `MAT->MTIPCAP` (tipo de captura) diferencia o **formato** de
captura esperado (`"I"` = IMEI, `"N"` = código Nextel/ESN, ou hexadecimal genérico), mas **quais**
produtos exigem captura é decidido pela lista na régua `_hexa`. Fonte: `capturahexa`
(`ganlib1.prg:6357`, `6382`) e `gravarHexa` (`ganlib1.prg:44823`, `45885` em `lib_wms.prg`).

[INFERÊNCIA] Não há comentário explícito no código explicando por que "hexadecimal" foi escolhido
como nome em vez de "IMEI"/"número de série" — mas a evidência da conversão de base deixa claro que
o nome é literal: o valor é fisicamente armazenado/comparado como uma string em base 16.

---

## Tabelas envolvidas (referência)

Ver descrição completa de campos/índices em
[data-model/04-estoque-movimentacao-wms.md](../data-model/04-estoque-movimentacao-wms.md). Resumo
funcional usado neste documento:

- **`HEX_EST`** — registro "mestre" da unidade física: código do produto (`ECOD`), filial onde
  está fisicamente (`EFIL`), o próprio hexa/IMEI (`EHEX`), e o vínculo corrente a pedido
  (`EPED`/`ETAB`) e/ou a NF de venda (`ENFV`/`ESERIE`/`EDTNFV`). É a tabela que responde
  "esse IMEI existe? Onde está? Está vinculado a algo?".
- **`HEX_RES`** — reserva de um hexa para um pedido específico (`REMP+RFIL+RPED+RTAB`), com o
  hexa efetivamente capturado em `RHEX` (preenchido só depois da bipagem/captura), conferente em
  `RCONF`, e um campo de controle de ação/fluxo `RACAO` (valores observados: `"S"` = nota fiscal
  Retira, `"W"` = Remessa Fast Incentivos, `"M"` = Múltipla Remessa — `hex_res.prg:438-441,1705`;
  outros valores de `pcAcao` documentados em comentário de `AtualizaHexaNota`,
  `ganlib3.prg:38346-38355`: `F`=faturamento antecipado no caixa, `N`=reimpressão N3 a partir de
  N1, `V`=VV a partir de Cupom, `R`=Remessa a partir de VF).
- **`HEX_CP`** — vínculo da unidade à nota fiscal de **compra/entrada** (`CHEX`, `CNFC`), usado
  principalmente para rastrear a origem de compra em trocas/garantias (`lib_m1.prg`).
- **`WMSPREROM`/`WMSPREROMCP`/`WMSPREROMNF`** — cabeçalho, itens e vínculo a NFs do
  **pré-romaneio de separação** enviado ao WMS (ver seção dedicada abaixo).

---

## Ciclo de vida do número de série (hexa/IMEI)

### 1. Vínculo na entrada/recebimento

O vínculo inicial de um IMEI a um produto acontece no recebimento de mercadoria (fora do escopo
profundo desta leitura — pertence ao domínio fiscal de entrada), gravando `HEX_EST` com `ECOD`
preenchido e `EPED`/`ETAB`/`ENFV` vazios (unidade "livre em estoque"), e criando o registro
correspondente em `HEX_CP` vinculando à nota de compra (`CHEX`, `CNFC`) — inferido pelas relações
declaradas em [data-model/04](../data-model/04-estoque-movimentacao-wms.md#hex_cp) e pelo uso de
`HEX_CP` em `lib_m1.prg` para validar a origem de compra de um IMEI durante trocas/garantias
(`ganlib1.prg:45139-45145`, busca `tb("hex_cp"); set order to 2; If DbSeek(hex_est->ehex)`).
**[INFERÊNCIA parcial]** — a rotina exata de gravação inicial de `HEX_EST` no recebimento não foi
lida neste levantamento (está fora do escopo de arquivos designado).

### 2. Reserva para um pedido

Quando um pedido de venda de celular é fechado, o sistema cria um registro em `HEX_RES` por
unidade a ser vendida (`REMP+RFIL+RPED+RTAB`), **antes** de qualquer captura de IMEI —
`RHEX` começa vazio. Este é o estado "reservado, aguardando bipagem". A tela
`emiss_nf_celular()` (`hex_res.prg:20-828`) e sua variante WMS `emiss_nf_celular_wms()`
(`hex_res_wms.prg:25-346`) são os pontos de entrada para: (a) capturar o IMEI de pedidos com
reserva pendente, (b) emitir a nota fiscal de remessa depois de capturado, e (c) no caso pós-pago,
realizar o "teste de linha" (habilitação) do celular. Fonte: título dinâmico da tela conforme
parâmetros `lCapturar`/`lPosPago`/`lPreLista` (`hex_res.prg:166-181`).

### 3. Captura/bipagem (vínculo definitivo do IMEI à venda)

A captura em si é feita por `capturahexa()` (`ganlib1.prg:6322-...`), que apresenta uma tela para
o operador digitar ou ler com leitor o código, valida o formato (dígito verificador de IMEI via
`digitoimei()`, `ganlib1.prg:6412-6417`; validação de prefixo para código Nextel,
`ganlib1.prg:6419-6424`), e devolve o valor para `gravarHexa()`
(`ganlib1.prg:44722-...`), que é a função central de gravação. `gravarHexa` executa, em sequência,
para cada unidade a capturar (loop `do while nContador<=qte`, `ganlib1.prg:44847`):

1. Busca o hexa em `HEX_EST` pela chave `empresa+filial+produto+hexa`
   (`ganlib1.prg:44932`: `seek str(empresa,1)+cFil_OL_NF+padr(codigo,14)+cHexadecimal`), com
   fallback para a filial `cFilEstReg()`/CD de São Paulo em regime especial
   (`ganlib1.prg:44934-44940`).
2. Se não encontrar → bloqueia a captura (mensagem abaixo).
3. Se encontrar mas já estiver vinculado a outro pedido (`eped>0`) → bloqueia.
4. Se estiver marcado como danificado (`edanif`) → bloqueia.
5. Se passar em todas as validações e a unidade estiver livre (`enfv=0 .and. eped=0 .and.
   empty(etab) .and. !edanif`) → grava `ETAB`, `EPED`, `ENFV` (se a NF já existir),
   `EDTNFV`, `ESERIE`, `EICCID` em `HEX_EST` (`ganlib1.prg:45052-45071`) e, para o fluxo de
   Retira (`hex_res->racao="S"`), também marca `hex_res->REMIT := "S"` (remetido) e copia
   `RNFREM`/`RSERIEREM` (`ganlib1.prg:45243-45246`, vide também `hex_res.prg:1241-1265`).

### 4. Baixa na venda / emissão de nota

Depois de todos os IMEIs de um pedido capturados, o operador confirma a impressão da NF de
remessa (`EmitirNotasRemessaCel()`, `hex_res.prg:1531-...`, ou o equivalente WMS
`WMS_Envia_RI02()` que também envia o pedido para separação no WMS — ver seção WMS). A validação
"todos os hexas foram capturados" antes de permitir a impressão é feita por `MarcaParaImprimir()`
(`hex_res.prg:1044-1158`), que:

- Reconta os registros de `HEX_RES` do mesmo pedido/rateio (`cChave`) com `RHEX` vazio — se
  algum existir, bloqueia com:
  **`"So sera possivel emitir a remessa deste pedido quando todos^os IMEIs forem capturados!"`**
  (`hex_res.prg:1152`).
- Confere se o pedido tem alguma nota já emitida com flag de erro (`TLOJFAT->FFLAG=9`) — se sim,
  bloqueia com:
  **`"Pedido: "+str(TMPHEX->RPED,7)+" "+TMPHEX->RTAB+" teve Emissao NF de Remessa^interrompida.
  Solicite ao Suporte de TI a inutilizacao da NF."`** (`hex_res.prg:1149-1150`).
- Verifica se algum item do pedido está com SKU indevido comparado ao que foi efetivamente
  comprado (`val_item_nao_comprado`, `hex_res.prg:1095`) — bloqueia com **`"SKU INDEVIDO NO
  PEDIDO !"`** (`hex_res.prg:1098`).
- Re-valida o vínculo hexa↔pedido em `HEX_EST` por segurança extra
  (flag de régua `_HEXA_VALIDA_VINCULO`, `hex_res.prg:1050,1122-1131`) — se o vínculo estiver
  incoerente entre `HEX_RES` e `HEX_EST`, bloqueia com **`"Pedido: " + Str(TMPHEX->rped, 7) + "/" +
  TMPHEX->rtab + " esta' com vinculo Incorreto!^Solicite ao Suporte de TI o ajuste para emissao da
  NF."`** (`hex_res.prg:1127-1128`).

### 5. O que acontece se o hexa não bater (produto errado escaneado / já usado)

Quando o operador bipa um IMEI que já está vinculado a outra venda, não pertence ao produto do
item do pedido, ou não existe na base, `gravarHexa()` interrompe a captura sem gravar nada e exibe
(ou retorna, se o processo for automático via WMS, `lProcWms=.t.`) uma das mensagens abaixo,
literalmente citadas do código:

| Situação | Mensagem exata | Fonte |
|---|---|---|
| Hexa não encontrado na base (`HEX_EST`) para essa filial/produto | `"1.Codigo hexadecimal nao disponivel nesta filial."+cFil_OL_NF+"^"+str(empresa,1)+cFil_OL_NF+padr(codigo,14)+cHexadecimal` | `ganlib1.prg:44944` |
| Hexa já vinculado a outro pedido (`eped>0`) | `"1.Codigo hexadecimal ja foi utilizado pelo sistema."` | `ganlib1.prg:44953` |
| Hexa marcado como danificado (`edanif`) | `"1.Codigo hexadecimal nao esta disponivel na Rua A."` | `ganlib1.prg:44962` |
| Nenhum código foi lido pelo leitor (campo vazio) | `"Nao foi capturado o codigo Hexadecimal"` | `ganlib1.prg:44920` |
| IMEI com dígito verificador inválido | `"Numero do Imei Invalido!!!"` | `ganlib1.prg:6414` |
| Código de controle Nextel inválido | `"Numero do controle NEXTEL invalido!!!"` | `ganlib1.prg:6422` |
| Caracteres inválidos digitados manualmente | `"Existem letras ou numeros digitados que nao pertence ao codigo. "` | `ganlib1.prg:6403` |
| Produto vendido a "CONSUMIDOR" mas exige hexa (regra fiscal) | `"ATENCAO^Este produto nao pode ser vendido^ com nota fiscal de consumidor ^Motivo LEGISLACAO !!!"` | `ganlib1.prg:44816,44825` |

Quando a captura ocorre via integração WMS (`lProcWms=.t.`), essas mesmas mensagens são devolvidas
como texto na variável `cMsgWms` em vez de exibidas em tela (`ganlib1.prg:44946-44949` etc.), e o
chamador decide o que fazer — ver seção [Checagem de IMEI em tempo
real](#checagem-de-imei-em-tempo-real-durante-a-separação-wms-ri13ri14).

Existe uma segunda camada de validação, específica do fluxo de **pré-romaneio WMS** (não do fluxo
de venda em loja), em `validaImeiOfRom_Wms()` (`lib_wms.prg:11047-...`), com seu próprio conjunto
de mensagens (a lista completa de tipos de documento tratados é
`"TZ_TS_TQ_TO_TD_WC_WD_TW_TJ_WB_TK_" + Regua("_MOV_CAP_HEXA")`, `lib_wms.prg:11049`):

| Situação | Mensagem exata | Fonte |
|---|---|---|
| Campo de IMEI vazio na mensagem do WMS | `"Nao foi capturado o codigo hexadecimal/Imei."` | `lib_wms.prg:11127` |
| Mesmo IMEI já usado nesta mesma confirmação (duplicidade dentro do lote) | `"Nao foi capturado o codigo hexadecimal/Imei."` *(reaproveita a mesma mensagem — ver observação abaixo)* | `lib_wms.prg:11131` |
| Produto não está configurado para exigir hexa | `"hexadecimal/Imei invalido."` | `lib_wms.prg:11184` |
| IMEI pertence a um produto diferente do item do romaneio | `"Codigo hexadecimal/Imei nao pertence a este produto."` | `lib_wms.prg:11141` |
| IMEI já vinculado a uma nota fiscal (para tipos de nota `TZ/TS/WC/TW/TJ`) | `"Codigo hexadecimal/Imei esta vinculado a uma nota fiscal."` | `lib_wms.prg:11145` |
| IMEI vinculado a outro pedido (exceto entrega-ponte, contrato terminado em `"EL"`/contendo `"ELVV"`) | `"Codigo hexadecimal/Imei esta vinculado a um pedido."` | `lib_wms.prg:11161` |
| IMEI existe mas não está fisicamente na filial do romaneio | `"hexadecimal/Imei nao esta locado nesta filial."` | `lib_wms.prg:11179` |
| Pré-romaneio informado não encontrado nesta filial | `"Nao encontrei o Pre-Romaneio nesta filial."` | `lib_wms.prg:11193` |

**Observação de qualidade de código**: a mensagem de "IMEI duplicado na mesma confirmação"
(`lib_wms.prg:11131`) usa o texto copiado da mensagem de "IMEI vazio" em vez de um texto próprio —
o comentário ao lado (linha 11130) mostra a intenção original: `//myalert("Codigo hexadecimal/Imei
ja foi capturado nesta confirmacao.")`, mas o texto passado para `aErroCheck` na linha seguinte não
usa essa string. **[INFERÊNCIA]**: parece bug de copy/paste — ao portar para o sistema novo, usar o
texto pretendido (`"Codigo hexadecimal/Imei ja foi capturado nesta confirmacao."`) para a mensagem
de erro correta ao usuário, mas **confirmar com o time** antes de mudar o comportamento observável.

A validação em `api-m1.prg` (integração de marketplace/venda M1, ver [seção
M1](#integração-m1-operadora-de-celular-e-rastreamento-de-imei)) usa ainda um terceiro conjunto de
mensagens equivalentes, na função `verifImeiDisp()` (`api-m1.prg:595-628`):

| Situação | Mensagem exata | Fonte |
|---|---|---|
| IMEI não localizado em `HEX_EST` | `"Codigo hexadecimal/Imei nao localizado."` | `api-m1.prg:622` |
| IMEI pertence a produto diferente do SKU do pedido | `"Codigo hexadecimal/Imei nao pertence a este produto."` | `api-m1.prg:611` |
| IMEI vinculado a outro pedido/tabela/filial (exceto entrega-ponte) | `"Codigo hexadecimal/Imei esta vinculado a um outro pedido."` | `api-m1.prg:616` |
| (API `getImei`) IMEI não localizado na base | `"Hexadecimal " + cHexa + " nao localizado."` | `api-m1.prg:237` |
| (API `getImei`) IMEI já reservado em `HEX_RES` | `"Hexadecimal " + cHexa + " ja reservado.\nFavor capturar outro hexadecimal."` | `api-m1.prg:242` |

---

## Regras de conferência (dupla bipagem)

### Conferência na venda em loja/CD (fluxo `hex_res.prg` sem WMS)

Não há, no fluxo manual de `hex_res.prg`, uma segunda bipagem **redundante** do mesmo IMEI para
confirmar — a "dupla checagem" observada é lógica, não física: o sistema exige (a) que o IMEI
exista e esteja livre em `HEX_EST` **e** (b) que, ao final, a contagem de `HEX_RES` capturados
bata com a quantidade do pedido (`MarcaParaImprimir`, ver acima) antes de liberar a emissão da NF.
Não foi encontrada, nos arquivos lidos, uma tela que peça ao operador para escanear o mesmo item
duas vezes como confirmação de digitação — a confiabilidade vem do próprio leitor de código de
barras/IMEI (o campo é `GET`, populado via captura, `ganlib1.prg:6387-6389`), não de dupla
confirmação manual. **[INFERÊNCIA]**: se existir bipagem dupla física em algum ponto de venda, ela
não está implementada nesta camada do GAN — pode ser um controle operacional (POP) fora do sistema.

### Conferência em tempo real durante a separação WMS (dupla checagem sistêmica)

O único ponto onde existe de fato uma **segunda validação sistêmica e independente** do IMEI,
depois da captura original na venda, é o fluxo WMS de separação — descrito em detalhe na próxima
seção. Resumo da regra: quando o item físico é separado no depósito (WIS/WMS), o coletor de mão
bipa o IMEI da caixa fisicamente retirada da prateleira e envia essa leitura ao GAN via mensagem de
integração (RI13); o GAN roda a mesma família de validações de `gravarHexa`/`validaImeiOfRom_Wms`
contra o que está gravado em `HEX_EST`/`HEX_RES`, e devolve **liberado (`"L"`)** ou **bloqueado
(`"B"`)** por item — ver [Checagem de IMEI em tempo
real](#checagem-de-imei-em-tempo-real-durante-a-separação-wms-ri13ri14). Esse é o mecanismo real de
"produto errado escaneado na separação é barrado antes de sair do CD".

### O que acontece se o hexa já estiver vinculado a outra venda

Coberto pelas tabelas de mensagens acima (`"Codigo hexadecimal ja foi utilizado pelo sistema."` /
`"...esta vinculado a uma nota fiscal."` / `"...esta vinculado a um pedido."` /
`"...ja reservado."`) — em todos os casos a captura é **rejeitada e nada é gravado**; o operador
deve capturar outra unidade fisicamente disponível. Não há fluxo automático de "roubar" o vínculo
de outra venda.

### Liberação de vínculo (cancelamento, devolução, NF cancelada)

Três mecanismos desfazem o vínculo hexa↔pedido/NF, todos limpando os mesmos campos de `HEX_EST`
(`ETAB`, `EPED`, `ESERIE`, e às vezes `ENFV`/`EDTNFV`/`EICCID`) e de `HEX_RES` (`RHEX`, `RCONF`,
às vezes `RICCID`):

1. **Interativo, ao remover um item já capturado na tela** (tecla `DEL` em
   `SearchEmissNFCel`/`SearchEmissNFCel_wms`) — só permitido se a NF ainda não foi impressa
   (`hex_res->REMIT<>"S"`); caso contrário bloqueia com **`"Nao seria permitido alteracao deste
   item pois ja foi impresso a nota!"`** (`hex_res.prg:947`, `hex_res_wms.prg:518`).
2. **Automático, ao processar cancelamento/devolução da NF de remessa** —
   `ValidaHexaPendente()` (`ganlib3.prg:42138-42196`) decide se o `HEX_RES` deve ser removido e o
   `HEX_EST` desvinculado, com base em: a NF estar cancelada (`frsaid->scanc`) ou ter entrada de NF
   associada (`frsaid->snfentr>0`); o pedido/item não ser mais encontrado em `FCARPED`/`FCARP_CP`;
   ou — via `psq_dvparc` — a quantidade do item ter sido devolvida integralmente
   (`ganlib3.prg:42144-42156`). Quando `lRemover` é verdadeiro, o registro de `HEX_RES` é
   **fisicamente excluído** (`DbDelete()`, `ganlib3.prg:42191-42193`), não apenas marcado.
3. **Assíncrono via job CRON** (`lib_hexa.prg`, ver achado nº 4 acima) — varre `HEX_EST` com
   pedido preenchido mas sem NF de venda, e desfaz o vínculo se o pedido correspondente não existir
   mais ativo em `FCARP_CP`/`FCARPED` (exceto para contratos de "entrega ponte", identificados por
   `RIGHT(ccontrat,2)="EL"` ou `"ELVV" $ ccontrat`, que preservam o vínculo mesmo com o pedido em
   outra filial — `lib_hexa.prg:148-151,172-175`), e também para NFs de venda que foram canceladas
   depois de emitidas (`nf_cancelada()`, `lib_hexa.prg:504-515`, checando `frsaid->scanc`). Toda
   liberação é logada em texto (`LogTxt(..., "lib_hexa")`) com mensagens como
   **`"(1) Pedido desvinculado do hexa: "+hex_est->ehex+" Pedido: "+ltrim(str(hex_est->eped))+"
   Tab:"+hex_est->etab`** (`lib_hexa.prg:154-155,183-184`) e
   **`"Pedido desvinculado (NF Cancelada) do hexa: "+hex_est->ehex+...`**
   (`lib_hexa.prg:326-327`).

---

## Fluxo de romaneio/separação WMS

### Visão geral

O CD físico usa um sistema WMS/WIS externo (integrado via filas/mensageria — chamadas de função
`WCS_*` e tabelas de staging `INTERFxxGANESB`/`INTERFxxESBGAN`). O GAN gera uma **pré-separação**
(pré-romaneio) por NF/pedido de venda para o depósito processar fisicamente, recebe de volta a
conferência item a item (inclusive IMEI, quando aplicável), e finalmente "oficializa" o romaneio
(gera o romaneio definitivo de expedição). As tabelas de estado são `WMSPREROM` (cabeçalho),
`WMSPREROMCP` (itens agregados por produto/rua) e `WMSPREROMNF` (vínculo pré-romaneio↔NF↔produto).

### 1. Criação da pré-separação (envio ao WMS)

Duas rotinas geram/enviam a pré-separação:

- **Fluxo de celular com hexa**: `WMS_Envia_RI02()` (`hex_res_wms.prg:1493-2083`), chamado a
  partir da tela `emiss_nf_celular_wms()` quando o operador confirma
  `"Confirma o envio dos pedidos para captura dos IMEI'S via WMS ?"`
  (`hex_res_wms.prg:319`). Para cada NF/pedido selecionado, monta um array de mensagem
  `[SDH]`/`[SDD]` (cabeçalho + detalhe de expedição — RI02, mensagem "expedition"), grava as
  mesmas informações na tabela de staging `INTERF02GANESB` (`hex_res_wms.prg:1927-1968`), cria ou
  atualiza o cabeçalho `WMSPREROM` (chave `EMPRESA+FILIAL+PREROM`, `PREROM` = número da NF de
  venda/venda futura, `TIPOREG` = `"N"` para NF normal ou `"F"` para pedido de faturamento
  antecipado — `hex_res_wms.prg:2005-2039`) e finalmente envia a mensagem via `WCS_expedition()`
  (`hex_res_wms.prg:2042`). Sucesso/falha do envio é logado em `ACOMPEXPWMS`/`ACOMPERREXPWMS`
  (`hex_res_wms.prg:2056-2072`) e reportado ao operador com **`"Sucesso no envio da mensagem ao
  WMS"`** ou **`"Falha no envio da Mensagem ao WMS"`**/**`"Houve erro no envio da mensagem da
  integracao de codigo '+cCodIntegr+' para o WMS"`** (`hex_res_wms.prg:2044-2081`).
- **Fluxo genérico (qualquer NF de venda, sem depender de hexa)**: `wms_carga_sep_corretor()`
  (`cor_preromwms.prg:181-523`), parte da ferramenta de correção manual `cor_preromwms()`. Cria o
  cabeçalho `WMSPREROM` (`TIPOREG := "P"`, "Pré-romaneio" genérico) e os itens `WMSPREROMCP`
  (quantidade solicitada por produto/rua, agregando NFs do tipo `DG`/`DC`/`6D` — devolução de
  cliente — de forma especial, contabilizando apenas a quantidade avariada recebida via
  `INTERF03ESBGAN`, `cor_preromwms.prg:274-292`) e `WMSPREROMNF` (um registro por NF/produto/rua).
  Trata também "conjuntos" de produto (kits): se o produto é um conjunto, replica as
  quantidades de falta/avaria proporcionalmente para todos os itens do conjunto
  (`WMS_ListaItensConj`, `cor_preromwms.prg:474-501`). Este é explicitamente um **corretor manual**
  — a tela avisa: **`"Esta opcao somente deve ser utilizada se o pre-romaneio foi processado^no
  WIS mas o mesmo persiste na tela de indicacao de Doca.^Voce ja fez as validacoes e deseja
  continuar?"`** (`cor_preromwms.prg:68`), ou seja, é um fallback operacional para quando o fluxo
  automático falhou, não o caminho normal.

### 2. Quem processa fisicamente

A separação física acontece no WMS/WIS (sistema externo), fora do GAN. O GAN só participa como
origem da ordem de separação (RI02) e, no fluxo de celular, como validador em tempo real de cada
IMEI bipado (RI13/RI14 — ver próxima seção). O retorno de quantidades conferidas/avariadas na
separação chega ao GAN via tabelas de staging `INTERF03ESBGAN`/`INTERF03ESBGAN_DET`, lidas por
`WMS_Ler_Retorno_Ficha()` (`lib_wms.prg:9087-9221`, usado no fluxo de trocas/`ftrocas`) e por
`wms_carga_sep_corretor()` (recebimento/conferência genérica, acima).

### 3. Checagem de IMEI em tempo real durante a separação (WMS, RI13/RI14)

Este é o mecanismo central de "dupla checagem" do domínio: quando o operador do CD bipa o IMEI de
uma caixa física durante a separação, o WMS envia uma mensagem RI13 ("Valida IMEI WMS") ao GAN,
processada por `WCS_CheckImei()`/`WMS_CheckImei()` (`lib_wms.prg:13038-13773`), que grava o pedido
de checagem em `INTERF13ESBGAN` e delega a validação de fato para `wms_ConfirmImei()`
(`lib_wms.prg:13790-13950`, comentário: *"Objetivo: Checa status do IMEI para WIS."*).

`wms_ConfirmImei` distingue dois casos pelo prefixo do identificador do pedido de origem recebido
na mensagem (`vArray[i,4]`, `lib_wms.prg:13843-13855`):

- Prefixo `"F"` → pedido de faturamento antecipado (venda direta, fluxo de loja/CD normal) →
  chama **`Capturar_Imei_Wms()`** (`lib_wms.prg:5830-5959`), que localiza o `HEX_RES` do pedido
  pela ordem do item (`RORDER`), confirma que o pedido está "packeado"
  (`fcarp_cp->DPACK`/`dPackPed`) e por fim chama **a mesma `gravarHexa()`** usada no fluxo manual
  de loja (`lib_wms.prg:5935`, com `lProcWms=.t., lCheckImeiWMS=lCheckImei`) — ou seja, **reusa
  integralmente as regras e mensagens de erro já documentadas na seção "O que acontece se o hexa
  não bater"** acima.
- Prefixo `"N"` → nota fiscal de venda já emitida (remessa) → mesmo caminho (`gravarHexa` via
  `Capturar_Imei_Wms`), mas posicionando por `NF+série` em vez de pedido.
- Prefixo `"P"` → pré-romaneio genérico (fluxo `cor_preromwms`/WMS_Envia_RI02) → chama
  **`validaImeiOfRom_Wms()`** (`lib_wms.prg:13878`, ver mensagens na seção anterior).

Se a captura/validação falhar, o item entra no array `aStatusImei` com status `"B"` (Bloqueado) e o
motivo do bloqueio (`cMotivoBloq`) é o texto da mensagem de erro correspondente
(`lib_wms.prg:13870-13883`); se passar, o status é `"L"` (Liberado). O GAN então monta e envia de
volta ao WIS a mensagem RI14 ("Confirmation") com o status por IMEI (`pConfirmImei`,
`lib_wms.prg:13915-13928`), persistindo também em `INTERF14GANESB` para auditoria
(`lib_wms.prg:13930-13943`). **Este é o ponto onde um IMEI escaneado incorretamente durante a
separação física é efetivamente barrado antes de a caixa seguir para expedição** — o WIS, ao
receber `"B"`, impede fisicamente a liberação daquele item na esteira/doca (comportamento do lado
WMS, fora do código GAN).

### 4. Oficialização do romaneio

`Wms_oficializa_romaneio()` (`lib_wms.prg:10961-11032`) transforma o pré-romaneio em romaneio
definitivo: monta e envia uma mensagem RI11 ("PackingList") com empresa/filial/pré-romaneio/placa
do caminhão/número do romaneio (`lib_wms.prg:10975-10994`), grava em `INTERF11GANESB` e chama
`WCS_packingList()`. **Como registrado no achado nº 1 acima, a chamada de
`validaImeiOfRom_Wms` dentro desta função está comentada** — a validação de IMEI, quando ocorre
para este fluxo, acontece antes (durante a separação, via RI13/RI14), não neste passo de
oficialização. Resultado do envio é logado em `ACOMPOFROMWMS` e reportado com
**`"Sucesso no envio da mensagem ao WMS"`** ou **`"Houve erro no envio da mensagem para o
WMS^" + GET_MQ_PACKINGLISTCONFIRMATION_ESB_GAN()`** (`lib_wms.prg:11010-11020`).

### 5. Cancelamento/estorno de romaneio

- `Wms_confirmar_saida_romaneio()` (`lib_wms.prg:497-...`) trata tanto a confirmação de saída
  quanto o **cancelamento total ou parcial** de um romaneio (parâmetro `cTipoIntegr` = `'A'`
  Aberto/`'C'` Cancelado, `cEnvio` = `'T'` Total/`'P'` Parcial — comentários em
  `lib_wms.prg:501-502`), inclusive para o fluxo especial "Fast Incentivos"
  (`lFstInc`, usa `EPRESEPEMB`/`EMB.STATUS = 3` em vez de `WMSPREROM`).
- `wms_estornar_nf_exp_romaneio()` (`lib_wms.prg:12532-...`) estorna a expedição de uma NF
  específica de dentro de um romaneio já oficializado.
- `Acomp_Estorno_Romaneio_WMS()` / `Log_Estorno_Romaneio()` (`gan_wms.prg:4881-5135`) são as
  telas de acompanhamento/consulta desses estornos (não lidas em profundidade — telas de
  relatório).

### 6. Recebimento com hexa (entrada de mercadoria via WMS)

`Wms_Retorno_Carga()` (`lib_wms.prg:60-306`) constrói, a partir de `INTERF03ESBGAN_DET` (retorno
do WMS após conferência de recebimento de uma carga), um array de hexas recebidos (`aHexas`,
convertendo `EAN→código GAN` via `ECADBAR`, `lib_wms.prg:280-303`) e outro de itens avariados
(`aDanif`), junto com a reconciliação de quantidade fiscal vs. quantidade fisicamente recebida por
produto (usando `DETENTLIB` — "detentes"/pendências de entrada — como tabela de trabalho). Como
registrado no achado nº 6, **não foi localizado nenhum chamador ativo desta função** no código
varrido — precisa confirmação antes de decidir se essa lógica de recebimento com hexa deve ser
portada como está, ou se foi substituída por outro mecanismo.

---

## Integração M1 (operadora de celular) e rastreamento de IMEI

M1 é o nome interno do projeto/marketplace de venda de linhas/planos de celular com operadoras
(arquivos `api-m1.prg`, `lib_m1.prg`, `m1_return_enabledevice.prg`; a plataforma parceira é
referenciada no código como "Pricez"/"PriceZ"). A interação com rastreamento de IMEI/hexa é direta
e acontece em três pontos:

### 1. Consulta de disponibilidade de IMEI antes do checkout

`getImei(cJson)` (`api-m1.prg:178-268`) é uma API JSON chamada pelo canal de vendas M1 para
verificar, **antes de finalizar o pedido**, se um IMEI que o vendedor está prestes a informar está
disponível: busca em `HEX_EST` (índice 3, por `EHEX`) e em `HEX_RES` (índice 3, por `RHEX`) — se
não encontrar em `HEX_EST`, retorna erro `"Hexadecimal " + cHexa + " nao localizado."`
(`api-m1.prg:237`); se já existir uma reserva em `HEX_RES` para esse hexa, retorna
`"Hexadecimal " + cHexa + " ja reservado.\nFavor capturar outro hexadecimal."` (`api-m1.prg:242`).
Nota: a variável `cHexa` é declarada mas **nunca recebe o valor de `hJson['imei']` do JSON de
entrada** neste trecho de código (`api-m1.prg:185`, sempre inicializada como `""` e nunca
reatribuída antes do uso em `DbSeek(cHexa)`) — **[INFERÊNCIA]**: aparenta ser um bug (a busca
sempre ocorre com string vazia), precisa confirmação/teste antes de portar o comportamento.

### 2. Validação de IMEI durante a montagem do pedido M1 (checkout)

`validateOrderM1()` (`api-m1.prg:517-593`) monta o resultado da validação de carrinho M1 e, para
cada item que não é chip nem plano (`"GH"` não é o prefixo do SKU e `"CHIP"` não está no SKU),
chama `verifImeiDisp()` (`api-m1.prg:595-628`) passando o IMEI informado pelo cliente/vendedor
(`hInfoM1["imei"]`). `verifImeiDisp` valida, nesta ordem: (1) o hexa existe em `HEX_EST`; (2) o
produto vinculado ao hexa é o mesmo SKU do item do carrinho; (3) se o hexa já estiver vinculado a
outro pedido/tabela/filial, e **não** for uma "entrega ponte" (contrato terminado em `"EL"` ou
contendo `"ELVV"`), rejeita. Mensagens já listadas na tabela da seção "O que acontece se o hexa não
bater".

### 3. Vínculo do IMEI ao pedido GAN após aprovação M1

`VincularHexaPedido(hPed)` (`api-m1.prg:726-791`) grava o vínculo definitivo `HEX_EST->EEMP/EFIL/
EPED/ETAB` a partir dos dados do pedido M1 aprovado. **Importante**: o código mostra que a
implementação original chamava `gravarHexa()` (bloco inteiro comentado,
`api-m1.prg:759-773`) e foi substituída por uma gravação direta de `HEX_EST` sem passar pelas
validações de `gravarHexa` (disponibilidade por filial, vínculo anterior, produto danificado, etc.)
— a versão ativa apenas faz `DbSeek(cHexa)` em `HEX_EST->(DbSetOrder(3))` e sobrescreve os campos
incondicionalmente se encontrar o registro (`api-m1.prg:775-788`). **[INFERÊNCIA]**: como a
validação já ocorreu antes em `verifImeiDisp` (chamada durante `validateOrderM1`), pode ser uma
simplificação intencional (evitar revalidar/reexibir telas interativas de `gravarHexa`, que tem
muita lógica de UI/`Alert()` incompatível com um fluxo de API), mas **precisa confirmação** — a
troca elimina, por exemplo, a checagem de "produto vinculado ao hexa é o mesmo SKU" no momento
exato da gravação (fica só na validação anterior, que pode estar dessincronizada se houver
concorrência entre dois pedidos M1 disputando o mesmo IMEI).

### 4. Liberação do IMEI quando a habilitação da linha é reprovada pela operadora

`m1_return_enabledevice.prg` processa a mensagem de retorno assíncrono da Pricez/operadora sobre o
resultado da habilitação da linha (ativação do plano no IMEI vendido). Em
`GravaDadosRetHab()` (`m1_return_enabledevice.prg:362-573`), se a habilitação foi **reprovada** e o
pedido é de loja (não do site — `!lTabSite`), o sistema:

1. Cancela o pedido de venda: `Despackped()` (desfaz o pack) seguido de
   `fcarped->(DbDelete())` (`m1_return_enabledevice.prg:539-544`).
2. **Libera o hexa de volta ao estoque**, limpando `ETAB`, `EPED`, `ESERIE` em `HEX_EST`
   (`m1_return_enabledevice.prg:546-551`) — mas **não** limpa `ENFV`/`EDTNFV`, ou seja, se já
   havia uma NF vinculada ela permanece referenciada mesmo com o pedido cancelado.
3. Registra ocorrência de auditoria: **`"PENDENTE DE CANCELAMENTO"`**
   (`m1_return_enabledevice.prg:553`) e, para venda em site (tabela de site), envia e-mail de
   alerta com o motivo retornado pela operadora
   (`M1_Email_Falha_Habilitacao`/`Ger_Email`, `m1_return_enabledevice.prg:525-533`) — assunto
   **`"PEDIDO M1 - HABILITACAO REPROVADA PELA OPERADORA"`**, corpo incluindo
   `"Motivo (Pricez) .: " + cStatusDescription`.

Ou seja: a reprovação da operadora **não** interrompe o processo de forma limpa e imediata — o
código deixa o pedido "pendente de cancelamento" (`cCodStatHab := "021"`) e só de fato exclui o
registro de `FCARPED` no mesmo passo, mas a liberação do hexa é parcial (campos de NF não são
limpos). **[INFERÊNCIA]** — merece confirmação se isso é intencional (rastreabilidade de que aquele
IMEI já teve uma NF emitida para ele, mesmo cancelada) ou lacuna.

---

## Resumo do ciclo de vida (diagrama textual)

```
[Entrada/Recebimento]
   HEX_CP (vínculo à NF de compra) + HEX_EST criado, livre (EPED=0, ENFV=0, EDANIF=0)
        |
        v
[Reserva do pedido]
   HEX_RES criado (RHEX vazio) — 1 registro por unidade a vender
        |
        v
[Captura/bipagem]  <-- gravarHexa() / capturahexa()
   valida: existe? já usado (EPED>0)? danificado (EDANIF)? produto bate?
   OK  -> HEX_EST.ETAB/EPED/ENFV/ESERIE preenchidos; HEX_RES.RHEX preenchido
   FALHA -> mensagem de erro, nada é gravado, operador tenta outra unidade
        |
        v
[Checagem WMS em tempo real durante separação física]  <-- RI13/RI14 (WCS_CheckImei)
   Capturar_Imei_Wms (venda direta/NF) ou validaImeiOfRom_Wms (pré-romaneio)
   Bloqueado ("B") -> WIS impede liberação física do item
   Liberado ("L")  -> item segue para expedição
        |
        v
[Emissão da NF de remessa]  <-- MarcaParaImprimir() valida 100% dos hexas capturados
        |
        v
[Romaneio oficializado]  <-- Wms_oficializa_romaneio() (RI11)
        |
        +--> [Cancelamento/devolução/NF cancelada] --> ValidaHexaPendente()/lib_hexa.prg (CRON)
                 desfaz vínculo: HEX_RES excluído, HEX_EST.ETAB/EPED/ESERIE limpos
```

---

## Arquivos lidos e relação com M1

Conforme solicitado, foi verificado especificamente como a integração M1 (celular) interage com o
rastreamento de hexa/IMEI — a relação **é direta e central** (não apenas tangencial): o próprio
fluxo de venda de celular com captura de IMEI (`hex_res.prg`/`hex_res_wms.prg`) já é construído em
torno do projeto M1 desde o parâmetro de entrada (`lM1`, `lCapturaPedM1`) até chamadas específicas
(`M1_Identifica_Pedido`, `M1_CapturarOsImeis`, `M1_checktefsite`, `M1_retornohabilitacao`,
`M1_DesvinculaImei`) espalhadas por `hex_res.prg`. As três APIs de `api-m1.prg` descritas acima
(`getImei`, `validateOrderM1`/`verifImeiDisp`, `VincularHexaPedido`) são o ponto de entrada externo
(marketplace) para esse mesmo mecanismo de `HEX_EST`/`HEX_RES`, e `m1_return_enabledevice.prg` é o
ponto de saída (liberação do hexa quando a operadora rejeita a habilitação da linha). O restante de
`lib_m1.prg` (14056 linhas, não lido integralmente) trata majoritariamente cálculo de subsídio,
conciliação financeira e status de pré-pedido com a operadora — fora do escopo de rastreamento
serializado, exceto pelos pontos já citados (`M1_DesvinculaImei`, chamado em `gravarHexa` antes de
uma nova captura de IMEI para pedidos M1, `ganlib1.prg:44928`, e `M1_PlanoFamilia`, que também
armazena `hexa`/`iccid` por linha do plano familiar).
