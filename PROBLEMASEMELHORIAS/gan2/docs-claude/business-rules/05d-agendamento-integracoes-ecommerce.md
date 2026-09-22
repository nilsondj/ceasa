# Fase 2 — Regras de Negócio: Agendamento de Serviço/Entrega e Integrações Externas (M1, VTEX, Site, Billing)

> Sub-tema da Fase 2 (regras de negócio). Cobre o agendamento de instalação/entrega de serviços, a
> integração com a operadora de celular via plataforma "M1"/PriceZ, a integração com a plataforma de
> e-commerce VTEX (pedidos, faturamento, rastreio, assinaturas), a ativação de cartões POSA e a
> integração financeira de marketplace (3P). Reconstruído por leitura integral dos arquivos pequenos/
> médios do escopo e por `grep` seletivo nas bibliotecas gigantes `ganlib1-6.prg` (60-90 mil linhas
> cada, não lidas na íntegra) e em `internet.prg`/`corretor_nfe.prg` (também não lidos na íntegra).
>
> Convenção: toda regra cita `arquivo.prg:linha` ou o nome da função; tudo que for deduzido sem
> confirmação explícita no código está marcado **[INFERÊNCIA]**. Mensagens de erro/alerta são citadas
> literalmente (em português ou inglês, conforme o código-fonte) sempre que encontradas.

---

## 0. Correção a uma premissa do levantamento anterior — FMP e FMPBEM não são financiamento

O levantamento de dados (`docs-claude/data-model/09-vendas-comissoes-metas-pdv-tef.md`) já havia
apurado, e este levantamento **confirma por leitura de código de negócio** (não apenas por uso de
campo), que:

- **FMP** é o cadastro de **campanhas de pontuação/bônus** por produto e tabela de preço (vigência,
  margem mínima exigida, pontos por unidade vendida, cota), apurado em `campanha_apur.prg` e impresso
  em `gan_epson.prg`. Não tem relação com financiamento de bem nem com M1/VTEX/agendamento.
- **FMPBEM** é o cadastro de **NCMs elegíveis à "MP do Bem"** — benefício fiscal federal de
  PIS/COFINS para bens de informática (Lei de Informática / Zona Franca de Manaus), cadastrado em
  `gan_1.prg` ("Cadastro de NCM's para a MP do Bem") e aplicado na emissão de nota fiscal
  complementar em `ganlib3.prg`. Também não tem relação com financiamento/parcelamento de bem.

Nenhum dos dois arquivos lidos neste sub-tema (`api-fastprime.prg`, `api-fastsignature.prg`,
`lib_m1.prg`, `lib_vtex.prg`, `api-billing-*.prg`) faz qualquer referência a FMP/FMPBEM. A hipótese de
"financiamento de bem" mencionada na tarefa original **não se confirma**; portanto, nenhuma regra de
financiamento foi documentada aqui. Se o produto "financiamento próprio"/"parcelamento" existir no
GAN, ele não está nestes arquivos — provavelmente é a condição de pagamento a prazo padrão
(`TCPG_VEN`), não uma tabela dedicada.

---

## 1. Assinaturas Fast Prime e Fast Signature (não são "agendamento", mas usam a mesma infraestrutura de fila)

Os arquivos `api-fastprime.prg` e `api-fastsignature.prg` **não implementam agendamento de serviço**
nem assinatura digital de documento. São dois processadores de fila MQ **estruturalmente idênticos**
(mesmo esqueleto `Main(p_tipo)`, mesmas funções auxiliares) que recebem, de um ESB externo, eventos de
**pagamento/cancelamento de assinatura recorrente** vendida no site/app (Fast Prime) ou em uma segunda
linha de assinatura chamada "Fast Signature" (SKU/serviço tipo `"SF"`). Apesar do nome sugerir
"assinatura digital de documento", **nada no código de `api-fastsignature.prg` trata de assinatura
eletrônica de documentos** — é uma segunda linha de produto de assinatura recorrente, com a mesma
mecânica de cobrança/cancelamento do Fast Prime, mas sem os ramos de VTEX, PIX e multa presentes no
Fast Prime. **[INFERÊNCIA]** o nome real do produto comercial "Fast Signature" não é revelado pelo
código; apenas a mecânica interna (tipo de serviço `"SF"`, vigência fixa de 365 dias) é conhecida.

### 1.1. Filas MQ e roteamento por evento (`Event.TypeID`)

- Fast Prime processa duas filas conforme `p_tipo`: `p_tipo=0/nil` usa
  `QL.SUBMITORDERSHORT.ESB.GAN.ASYNC.IN` / `QL.SUBMITORDERSHORT.GAN.ESB.ASYNC.IN` (fila de
  assinatura); `p_tipo=1` usa `QL.APIFASTPRIME.ESB.GAN.SYNC.IN` / `QL.APIFASTPRIME.GAN.ESB.SYNC.IN`
  (fila genérica, hoje só atende a função `getServiceInstallQuantity`).
  Fonte: `api-fastprime.prg:317-340`.
- Fast Signature usa as mesmas duas filas só que com os papéis trocados: `p_tipo=0/nil` usa
  `QL.APIFASTSIGNATURE.*` e `p_tipo=1` usa `QL.SUBMITORDERSHORT.*`.
  Fonte: `api-fastsignature.prg:304-328`.
- O roteamento do evento de assinatura é feito pelo campo
  `submitOrderShortRequest.SubmitOrders.Order.Event.TypeID`:
  - `"BILL_PAID"` → valida o payload (`fValidaPedido`) e processa o pagamento/renovação/multa
    (`PostAssinatura`).
  - `"SUBSCRIPTION_CANCELED"` → processa cancelamento (`CancelAssinatura`).
  - `"CHARGE_REFUNDED"` → **não implementado** ("chamar função de devolução parcial de valores -
    estorno - Não será usado", comentário no código).
  Fonte: `api-fastprime.prg:163-170`, `api-fastsignature.prg:149-156`.
- Cada mensagem recebida é persistida em `LOG_MENSAGEM_MQ` (status `F`→`E`/sucesso, com
  `ultima_ocorrencia` recebendo os erros concatenados por `|`) antes de ser processada — auditoria
  completa de toda mensagem de assinatura recebida, inclusive as que falham.
  Fonte: `api-fastprime.prg:131-153,258-297`.

### 1.2. Pagamento de assinatura (`PostAssinatura`)

- Cria/valida o cliente (`CadastraClienteSitexGAN`) por CPF; **CNPJ é rejeitado** com a mensagem
  literal `"Nao eh permitida venda para Pessoa Juridica, venda nao processada"`; CPF ausente gera
  `"Nao foi informado CPF, venda nao processada"`.
  Fonte: `api-fastprime.prg:469-478`, `api-fastsignature.prg:397-403`.
- Cria um registro de serviço avulso em `FRSERV_TMP` com `GSERV = "H"`→ na verdade
  `ConverteSiglaToTipo("AX")` para Fast Prime e `ConverteSiglaToTipo("SF")` para Fast Signature,
  `GPED := 9999999` (pedido "avulso", sem vínculo com pedido de venda), `GNF := 999999`,
  `GCOMISV := valor * percentualComissaoPrime(dDTpedido)` (Fast Prime tem comissão de vendedor
  parametrizada por data; Fast Signature grava `GCOMISV := 0.00`, sem comissão).
  Fonte: `api-fastprime.prg:565-635`, `api-fastsignature.prg:483-546`.
- **Vigência do plano**: Fast Prime distingue por regra na tabela `Regua`:
  - se o SKU está em `Regua("_ASSVIGMENSAL")` (ou é multa) → vigência de **30 dias** a partir da data
    do pedido, 1 parcela, condição de pagamento `"79"` (cartão de crédito à vista).
  - se está em `Regua("_ASSVIGANUAL")` → vigência de **365 dias**, parcelamento conforme
    `InstallmentQuantity` recebido (de-para para código de condição de pagamento
    `getCodigoPagtoCredito`), ou 12x/condição `"77"` como padrão se não vier parcelamento.
  Fast Signature **não distingue mensal/anual**: sempre grava vigência fixa de **365 dias**
  (`GDTGAREND := dDTpedido + 365`).
  Fonte: `api-fastprime.prg:585-598`, `api-fastsignature.prg:499-509`.
- **Meio de pagamento PIX** (só existe no Fast Prime): se `cDescBandeira != 'PIX'`, grava
  transação em `TLOJTEF` (cartão) com o número do banco resolvido por `TEF_Tombamento`, incluindo
  tratamento especial para adquirentes `GETNET`/`REDE`/`PAYPAL`. Se for PIX, **não grava `TLOJTEF`** —
  em vez disso chama `AddControlePix` duas vezes (uma para inserir com o Pix ID vazio, outra para
  atualizar com o `TNSUNumber` recebido como `PixId`) e usa caixa `96`/`97` conforme a bandeira seja
  cartão ou PIX (`ncx := If(cDescBandeira != 'PIX', 96, 97)`).
  Fonte: `api-fastprime.prg:406,416,643-717`.
- De-para de código de parcelas → condição de pagamento (comum aos dois arquivos, tabela hardcoded):
  `{1=>"79", 2=>"61", 3=>"74", 4=>"67", 5=>"86", 6=>"96", 7=>"83", 8=>"71", 9=>"81", 10=>"75",
  11=>"76", 12=>"77", 18=>"CD", 24=>"CJ"}`; se a bandeira for `"PIX"` retorna `"PX"`; se 1 parcela e o
  código da bandeira estiver na régua `_BCODEB` (lista de bandeiras de débito), retorna `"78"`.
  Fonte: `api-fastprime.prg:814-836` (Fast Signature tem a mesma tabela sem o tratamento de PIX/débito:
  `api-fastsignature.prg:664-676`).
- **Integração com pedido VTEX (só Fast Prime)**: se `Order.SystemSource == "VTEX"`, antes de
  processar valida duplicidade via `validaPedidoVtex()` (ver §5.5); gera o "pedido site" GAN via
  `geraPedSiteVTEX(cPedidoVtex)`; grava o de-para em `PEDIDO_VTEX` (`GeraPedidoGANxPedidoVTEX`) e o
  item (`GeraItemPedidoVTEX`); ao final, se o pedido tiver conta/SKU VTEX, chama
  `Update_Tracking_VTEX_Service` para avançar o status do pedido na VTEX por `StartHandling` →
  `ServiceInvoice` → `ServiceFinished`.
  Fonte: `api-fastprime.prg:420-464,637-641,781-790`.
- Após concluir a venda: gera lançamento de caixa (`Gera_TcrecSrv`, `Gera_TlojMov`), vincula o serviço
  ao caixa (`FRSERV->glanccx`), emite a NF de serviço automaticamente
  (`GeraNFServ_Automatico`, **exceto se for registro de multa** — `lMulta`), grava o histórico do
  benefício em `GravaGY` (arquivo "EDADOSINP"/GY, tipo "1"=facultativo/"2"=compulsório conforme haja
  valor cobrado) e imprime o recibo/termo em PDF via `Imp_ReciboPrime`, salvo se a tabela de venda
  estiver na régua `_NOIMP_RECIBO_PRIME`.
  Fonte: `api-fastprime.prg:744-803`.

### 1.3. Cancelamento de assinatura (`CancelAssinatura`)

- Localiza o serviço ativo em `FRSERV` por cliente + filial `"00"` + NF `999999` + pedido `9999999` +
  tabela + código de serviço (`GCODS`), com `GSTATUS <> "C"` e a data de cancelamento dentro do
  intervalo `[GDTGARIN, GDTGAREND]`.
  Fonte: `api-fastprime.prg:1260-1303`, `api-fastsignature.prg:1094-1118`.
- **Regra crítica de janela de 7 dias**: `lCanc7Dias := (dDataCanc - frserv->gdtvengar) <= 7`. Se a
  data de cancelamento estiver **até 30 dias** após a venda, chama `CancServNFServ` (cancela a NF de
  serviço). Mas se **não** estiver dentro dos 7 dias (`!lCanc7Dias`), a função **retorna
  imediatamente sem executar nenhuma outra ação** — comentário explícito no código:
  *"Caso o cancelamento ocorra acima de 7 dias, não realiza nenhuma ação"*.
  Fonte: `api-fastprime.prg:1306-1313`, `api-fastsignature.prg:1122-1129`.
- Dentro da janela de 7 dias, o cancelamento: marca `FRSERV->GSTATUS := "C"`, grava usuário/data de
  cancelamento (`sen_nome` = `"FASTPRIME"` ou `"FSIGNATURE"`), cria lançamento de estorno em `TCREC`
  com valor negativo (`(nValorServ - frserv->gcancdif) * -1`), grava `GravaGY` com status `"C"` e
  contabiliza via `Contabiliza("PX"/"PF", ...)` — `"PX"` para Fast Prime, `"PF"` para Fast Signature.
  As variáveis de estorno pró-rata (`nVlrCred`, `nIOFPremioRestituicao`, `nValProRata`, `nEncargo`)
  estão **todas zeradas no código** (comentário: cálculo de prêmio de restituição foi desativado — não
  há estorno proporcional, o cliente recebe reembolso integral do valor pago dentro da janela).
  Fonte: `api-fastprime.prg:1314-1389`, `api-fastsignature.prg:1131-1204`.
- Se nenhum registro de serviço for localizado: erro
  `"Nao foi encontrado registro de servico para ser cancelado-cliente:<cli>-fil:<fil>-nf:<nf>-cod_mensagem:<id>"`
  (Fast Prime) ou variante sem o rótulo "cliente:" (Fast Signature).
  Fonte: `api-fastprime.prg:1393-1396`, `api-fastsignature.prg:1208-1211`.

### 1.4. Validação de payload (`fValidaPedido`) — idêntica nos dois arquivos

Valida presença/tipo de dezenas de campos aninhados do JSON `submitOrderShortRequest` (dados do
cliente, endereço, item do pedido, dados de cobrança/cartão). Toda ausência gera uma mensagem
`"missing <caminho.do.campo>"` e todo valor vazio/zero gera `"Invalid <NomeDoCampo>"` — ambas em
inglês, literais, ex.: `"missing SubmitOrders Customer CustomerInfo Address ZIPCode"`,
`"Invalid CPFNumber"`, `"Invalid AuthorizationNumber"`. CPF é validado por tamanho mínimo de 11
caracteres (`len(...) < 11`). Fonte: `api-fastprime.prg:839-1086`, `api-fastsignature.prg:679-926`.

### 1.5. `getServiceInstallQuantity` — consulta de "instalações" ligadas ao Fast Prime

A fila genérica (`p_tipo=1`) atende apenas a função `"getServiceInstallQuantity"`: recebe `cpf` +
`flagService` ("FREE" ou outro) e devolve a lista de certificados de serviço **tipo `"I"`** (garantia
estendida?) com `GCODS` iniciando em `"GI"`, filtrando por vigência do plano Fast Prime do cliente
(`fFastPrimeCustomerStatus`) e por `cModoInst`: `"FREE"` retorna apenas serviços com `GVRSERV == 0.01`
(serviço "gratuito", cortesia do plano); qualquer outro valor retorna serviços com `GAXBENEF == "S"`
(marcados como beneficiados pelo plano de assinatura). Cada item devolvido inclui
`serviceSchedule` = `GDTAGENDA` (data de agendamento do serviço, se já agendado) — **[INFERÊNCIA]**
este é o único ponto do sub-tema em que o Fast Prime consulta diretamente o campo de agendamento de
serviço, sugerindo que o app/site consulta esta API para saber se a instalação relacionada ao
benefício do plano já foi agendada. Fonte: `api-fastprime.prg:1089-1182` (idêntica em
`api-fastsignature.prg:929-1022`).

---

## 2. Agendamento de serviço de instalação — motor legado (FAGINST/FAGLOG) e migração para API

O agendamento de instalação (ex.: montagem de móveis, instalação de eletrodoméstico) tem **dois
motores coexistindo** no código:

1. **Motor legado**, baseado nas tabelas DBF/Oracle `FAGINST` (grade de horários) e `FAGLOG` (log de
   alterações de agenda), manipulado por telas e funções em `ganlib1.prg`/`ganlib3.prg`.
2. **Motor novo, baseado em API/microsserviço** ("GI" = provavelmente "Gestão de Instalação"),
   cujas funções centrais (`GI_NovaAgenda`, `GI_AGENDA_VIA_API`, `GI_BuscaStatusAgenda`,
   `API_ConsultaDadosOS`) residem em `lib_serv.prg:29,4612,13288,14081` — **arquivo fora do escopo
   desta leitura**, mas cujo ponto de entrada é usado extensivamente pelos arquivos lidos
   (`api-billing-srv.prg`, `ganlib3.prg`). Praticamente toda rotina legada de agenda hoje começa com
   `If GI_NovaAgenda() ... Return` ou similar, **desabilitando-se a si mesma** quando o motor novo
   está ativo. **Recomenda-se leitura de `lib_serv.prg` em levantamento futuro** para especificar
   completamente o motor novo (endpoints, contrato de dados) — não foi lido aqui por estar fora do
   escopo definido para esta tarefa.

### 2.1. Grade de horários legada (`FAGINST`)

- Chave de agendamento: **base de instalação** (`AGTIPO`/`cBase`) + **linha de produto**
  (`AGLINHA`) + **data** (`AGDATA`) + **período** (`AGPER`, um de `"M"` manhã / `"T"` tarde /
  `"N"` noite) + **sequência de vaga** (`AGSEQ`, de 1 a 99 — até 99 vagas por período/linha/base/dia).
  Fonte: `ganlib1.prg:34963-35068` (`F_BloqueioAgenda`, chave montada em `35027`).
- **Bloqueio de agenda** (`F_BloqueioAgenda`): permite a um usuário bloquear em massa um intervalo de
  datas para uma ou mais linhas de produto, criando registros "fantasma" em `FAGINST` com
  `AGNF := 999999`, `AGFIL := "TT"` e observação
  `"AGENDA BLOQUEADA POR: <usuário> <data> <hora>"`. Regras de janela de bloqueio
  (`Vld_DataFinalBloqueio`, `ganlib1.prg:35097-35121`):
  - Data final deve ser ≥ inicial, senão `"Data Final deve ser maior ou igual a Inicial!"`.
  - O intervalo máximo de bloqueio depende do horário atual em relação a um "horário limite"
    (`Regua("_AGENDA_BLOQ_HORARIO")`): antes do limite, o prazo máximo é `Regua("_AGENDA_BLOQ_ANTES")`
    dias; depois do limite, `Regua("_AGENDA_BLOQ_DEPOIS")` dias. Se excedido:
    `"Intervalo nao pode ser maior que <N> dias."` + (se já passou do horário limite)
    `"Bloqueio em Rajada limitado apos <horário>"`.
  - Toda ação de bloqueio é logada (se `Regua("_AGENDA_BLOQ_LOG") == "SIM"`) em `agenda_bloqueio` com
    usuário, data/hora de início e fim do bloqueio (`LogBloqueioAgenda`,
    `ganlib1.prg:35074-35090`).
  - Se o motor novo estiver ativo (`GI_NovaAgenda()`), a tela inteira é substituída pela mensagem
    `"OPCAO DESABILITADA - RFS 1975 - AGENDAMENTO"`. Fonte: `ganlib1.prg:34981-35064`.
- **Exclusão de OS ao desfazer agendamento** (`DeletaOsRelacionadaAoAgendamento`): ao remover um
  agendamento, apaga da tabela `FSERVOS` as ordens de serviço vinculadas que ainda não foram
  concluídas (`!fservos->fconcluido`) e limpa os campos de instalador/OS/horário/duração de `FAGINST`
  (`agusinst`, `agos`, `agmbtipo`, `agmbgerado`, `aghrinicio`, `agduracao`, `agnfemit`, `aginstdif`).
  Fonte: `ganlib1.prg:34899-34940`.

### 2.2. Regras de reagendamento (`ValidaReagendamento`) — motor legado

Função central que decide se um novo agendamento pode substituir um existente para a mesma
NF/linha/cliente. **Desabilitada** (retorna sempre `.T.`, ou seja, permite sem restrição) quando o
motor novo (`GI_NovaAgenda()`) está ativo — `ganlib3.prg:66446-66448`. No motor legado:

- Determina o perfil do usuário logado: `SAC` (`myat(sen_nome,_sac)>0`), `Gerente` de tabela de venda
  específica (`myat(sen_nome,_gertb)>0`, tabelas obtidas de `SGANGER`) ou `Vendedor`
  (`gansenha->sgrp == "VENDEDOR"`). Fonte: `ganlib3.prg:66466-66496`.
- Procura, na chave da NF/pedido/cliente, um agendamento existente na mesma linha de produto.
  Três variações de busca conforme o parâmetro `cPn`: `"C"` (por cliente, usado quando
  `nDocVinc == 999999`, i.e. serviço avulso), `"N"` (por nota fiscal), `"P"` (por pedido).
  Fonte: `ganlib3.prg:66503-66568`.
- **Regras de bloqueio, com mensagens literais**:
  - Reagendar para a data de hoje: bloqueado —
    `"Reagendamento para o proprio dia, ^somente permitido para Equipe de Monitoramento da sua regiao! ^Ligue para o SAC: 3232-3232."`
  - Reagendar para data anterior a hoje: bloqueado —
    `"Reagendamento com data inferior ao dia atual nao permitido, ^favor verificar com a Equipe de Monitoramento ^da sua regiao! Ligue para o SAC: 3232-3232."`
  - Já existe agendamento **na mesma linha** e o usuário **não** é SAC nem Gerente da tabela da NF
    (e não é o próprio usuário que criou o agendamento original): bloqueado —
    `"Ja existe agendamento, o reagendamento, somente sera possivel ^ pelo Gerente da Tabela Vendedora! ^Ligue para o SAC: 3232-3232."`
  - Já existe agendamento na mesma linha e o usuário É SAC ou Gerente da tabela: pergunta
    `"Ja existe um agendamento, deseja reagendar ?"` (Sim/Não); se sim, libera a data anterior e
    permite a nova; se não, `"Reagendamento nao efetuado para a nova data por sua opcao."`.
  - Existe um agendamento **com data igual ou anterior a hoje** já registrado (situação inconsistente
    — deveria ter sido baixado): bloqueado —
    `"Existe agendamento com data igual ou anterior a hoje, ^favor verificar com a Equipe de Monitoramento. ^Ligue para o SAC: 3232-3232."`
  - Agendamento cairia no dia seguinte mas já passou do **horário de corte** (ver §2.3): bloqueado
    silenciosamente (mensagem já emitida por `ValHoraCorte`).
  - Linha de produto diferente da já agendada, ou nenhum agendamento anterior: **permitido** sem
    restrição.
  Fonte: `ganlib3.prg:66570-66624`.

### 2.3. Horário de corte (`HorarioCorteAgendamento` / `ValHoraCorte`)

- Existem **dois horários de corte distintos por região**: um para São Paulo e Rio de Janeiro
  (`Regua(cHora_Corte1)`) e outro para os demais estados (`Regua(cHora_Corte2)`), editáveis por tela
  apenas por usuários autorizados (`Regua(cHora_Pode)`, verificado por `MyAt(sen_nome, ...)`); se não
  autorizado: `"Usuario Nao Autorizado a Mudar Horarios de Corte!"`. Editável apenas em modo legado —
  se `GI_AGENDA_VIA_API()`, a tela mostra `"(API) Utilize a aplicacao de micro servicos."` e não
  permite edição local. Fonte: `ganlib3.prg:67018-67121`.
- `ValHoraCorte(cTipo, dDataAgenda, lMensagem)`: se a data de agenda já é hoje ou passado, retorna
  falso direto. **Regra especial de sábado**: aos sábados (`DoW(Date())==7`), se a data desejada é a
  segunda-feira seguinte (`Date()+2`) e já passou do horário de corte da região do estado
  (`"NR"` = São Paulo/Rio de Janeiro usa `cHora_Corte1`; demais usam `cHora_Corte2`), bloqueia com
  `"Entre em contato com a equipe de Monitoramento ^ultrapassou o horario de corte."`.
  Fonte: `ganlib3.prg:67150-67177+` (função continua além do trecho lido; comportamento para dias
  úteis normais não foi confirmado neste levantamento — **[INFERÊNCIA]** presumivelmente aplica a
  mesma checagem de horário de corte para o dia seguinte em qualquer dia da semana, não só sábado,
  mas isso não foi confirmado por leitura completa da função).

### 2.4. Log e notificação de alteração de agenda (`FAGLOG`)

`GravaAgendamento3Tela` grava, a cada alteração de agenda, um registro em `FAGLOG` com empresa/
filial/NF/série/cliente antigos e novos, período antigo e novo, data do evento, usuário e tipo de
evento (`cTipo_faglog`: `R`=Reagendamento, `C`=Cancelamento, `E`=Exclusão, `T`=Transferência —
conforme comentário em `EnviaNetMailAgendamento`). Após gravar, `EnviaNetMailAgendamento` envia
netmail interno para os grupos de instalação e de loja da tabela vendedora (destinos configurados nas
réguas `_AGENDATABINST` e `_AGENDATABLOJA`). Fonte: `ganlib3.prg:66833-66925` (corpo completo de
`EnviaNetMailAgendamento` não foi lido até o fim).

### 2.5. Gate de faturamento: pedido não pode ser faturado com instalação pendente de agenda

`validaAgendaInstal(cExtOrderId, aErro)` — chamada obrigatória em `postBillingInvoice`/
`postBillingInvoice_v2` sempre que o canal é `APP-VENDEDOR` (`api-billing-invoice.prg:568`) —
verifica se todo serviço com código iniciando pelo prefixo de instalação (`Regua("_instalacao")`),
ainda sem status `"A"`/`"C"`, está com status de agenda `STATUS_PRE_VISITA` no motor novo
(`GI_BuscaStatusAgenda`, consultado somente se `GI_AGENDA_VIA_API()` estiver ativo). Se não estiver
agendado, adiciona ao array de erros:
`"Servico [<GCODS>] nao esta agendado: STATUS [<código>]"` — e o faturamento é interrompido.
Serviços com código iniciando em `"GIKM"`/`"GIGB"` são explicitamente **isentos** dessa validação.
Fonte: `api-billing-srv.prg:17-106`.

### 2.6. Concretização do agendamento no faturamento (`updateServiceData`)

Ao faturar um pedido com serviço de instalação pendente, `updateServiceData` consulta os dados
definitivos da OS via `API_ConsultaDadosOS(0, GCERT)` (retorna `scheduleDate`, `period`, `osNumber`,
`obs1..obs3`), grava em `FRSERV_TMP`:
- `GDTAGENDA` = data agendada (convertida de `"YYYY-MM-DD..."` para `Date`)
- `GTURNO` = período (`"M"`/`"T"`/`"N"`, exibido como "MANHA"/"TARDE"/"NOITE")
- `GIDAGENDA` = chave composta `AAMMDD (6) + turno (1) + osNumber (7 zeros à esquerda)`

Em seguida atualiza o status da OS para `STATUS_PRE_VISITA` (`GI_Atualiza_Status_OS`), grava duas
ocorrências no histórico do pedido (`AdicionaFPOcorr`, tipo `"IP"`): uma com o resumo
`"AGENDAMENTO PARA INSTALACAO REALIZADO COM SUCESSO."` + data/turno + número da OS (com marca
`"[Login Gestao]"` se o vendedor pertencer à régua de gestão), e outra com as observações digitadas
pelo atendente da API (`obs1`/`obs2`/`obs3`). Se a localidade de entrega **não** estiver sujeita à
"Lei da Entrega" (`GetTipoCalc_Lei`), grava um registro em `FEMAILCLI` (`ETIPO := "S"`,
`EAGENDADO := "S"`) para envio posterior de e-mail ao cliente; caso contrário, imprime/envia o aviso
imediatamente via `Imp_Instal_LeiEntrega`. Por fim, envia netmail interno ao vendedor do serviço com
o resumo do agendamento (cliente, data/turno, serviço, número da OS, chave do pedido).
Fonte: `api-billing-srv.prg:225-453`.

### 2.7. Composição de valores de serviço no fechamento (`calcServices`)

Separa o valor total de serviços do pedido em quatro categorias, usadas tanto para o faturamento
quanto para a validação de total recebido em `postBillingInvoice`:
- **garantia** — tipos de serviço `G`, `S`, `Q` (garantia estendida / seguro / quebra).
- **instalação** — demais tipos, exceto tipo `K` (POSA) e exceto tipo `B`/`Y` com valor `0.01`
  (serviço de cortesia/benefício sem custo).
- **embutido** — soma dos serviços marcados `GEMBUT_CUP` (frete/serviço embutido no cupom), somado
  tanto na categoria garantia quanto na instalação conforme o tipo do serviço.
- **POSA** — soma isolada dos serviços tipo `K`.
`total = garantia + instalacao + embutido + POSA`. Fonte: `api-billing-srv.prg:112-220`.

---

## 3. Agendamento/cálculo de entrega — motor de shipping (Jitter) compartilhado entre canais

Diferente do agendamento de **instalação** (que roda majoritariamente no motor GI, interno), o
agendamento/cálculo de **entrega** (frete, prazo, janela agendada) é feito por chamada síncrona a uma
**API externa de logística chamada "Jitter"** (nome inferido do nome da fila MQ), acessada por um
wrapper comum em `ganlib5.prg` e consumida tanto pelo fluxo VTEX (`lib_vtex.prg`) quanto pelo fluxo
"site"/loja tradicional.

### 3.1. Wrapper comum de shipping (`ganlib5.prg`)

- `ConsultaShipping(cEnvioShipping, hRetorno, lNoMsg, cFilPed, lIsVTEX)` — `POST /api/shipping/calculate`.
  Fila depende do canal: pedidos VTEX usam `GET_QL_SHIPPINGCALLHTTP_GAN_JITTER_SYNC_IN()` /
  `..._JITTER_GAN_SYNC_IN()`; demais canais usam `GET_QL_SHIPPINGCALLHTTP_GAN_ESB_PRIORITY_IN()` /
  `..._ESB_GAN_SYNC_IN()`. Se a resposta vier vazia: `"Erro no retorno, aguarde alguns minutos e
  tente novamente"`. Se vier com chave `"error"`: `"ERRO:=<code> - <message>"`. Se a entrega
  calculada aponta para um CD diferente do CD do pedido, ou não há nenhuma opção de entrega para o
  CEP: `"Nao existem opcoes de entrega para atendimento ao CEP informado."`.
  Fonte: `ganlib5.prg:14015-14101`.
- `Efetiva_Shipping(hEscolha, cIDReserva, hRetEfetivou, lNoMsg, lIsVTEX)` — `POST
  /api/efetivacao/reservas`, confirma (efetiva) a reserva de capacidade logística escolhida pelo
  cliente/operador. Mesma lógica de fila dupla (Jitter para VTEX, ESB Priority para os demais).
  Fonte: `ganlib5.prg:15379-15420+`.
- `Cancela_Shipping(cIDReserva, lIsVTEX)` e `ConsultaReservaAPI(cIDReserva, hRetConsulta, lNoMsg,
  lIsVTEX)` completam o CRUD de reserva de entrega (cancelamento e consulta de status da reserva) —
  assinaturas confirmadas em `ganlib5.prg:15946,16761`, corpo não lido em detalhe.
- `TipoEntregaPedido_Shipping(...)` resolve o tipo de entrega do pedido (normal, agendada, click&
  collect etc.) — assinatura confirmada em `ganlib5.prg:16161`, corpo não lido em detalhe.

### 3.2. Cálculo específico de entrega agendada/efetiva para VTEX

`MiniShipping_CalculateEfetiva` (`lib_vtex.prg:3283-3532`) e `Trata_Entrega_VTEX`
(`lib_vtex.prg:6721-6970`) são duas implementações quase idênticas (a segunda parece uma evolução/
substituta da primeira, com suporte a "operador logístico" via `cOpLogistico`) que:

- Chamam `POST /api/shipping/calculate-efetiva` (`MiniShipping_CalculateEfetiva`) ou o wrapper
  genérico `ConsultaShipping` (`Trata_Entrega_VTEX`) com o payload: CEP, tabela de venda, data-base,
  CD de atendimento (`cdPedido`, com regra especial: filial `"63"` é sempre convertida para `"33"`
  ao consultar o CD, exceto se um operador logístico específico for informado), e a lista de produtos
  do pedido (peso, dimensões, tipo, linha — obtidos de `ECADMAT`/`ECADSTRU`, com tratamento especial
  para "conjuntos" `CJ` que se decompõem em múltiplos volumes).
- **Tipos de entrega**: `"tiposEntrega"` recebe o tipo pedido (`cTipoEntrega`); se o tipo é
  `"Agendada"` ou `"Programada"`, o payload inclui adicionalmente `periodo` e `dataEntrega`
  (a janela escolhida pelo cliente). Para Click&Collect, a tabela de venda é forçada para `"CC"` e a
  lista de tipos de entrega é normalmente vazia, exceto em Cross Docking D+X.
  Fonte: `lib_vtex.prg:3296-3312,6761-6772`.
- A resposta da API (`hRetorno["entregas"][1]["listaServicosLogisticos"]`) pode conter, por serviço
  logístico, um array `"agenda"` com múltiplas combinações de `dataPrevistaEntrega` +
  `periodos.tipo`. O código varre esse array procurando a combinação que **bate exatamente** com a
  data e o período escolhidos pelo cliente (`dDataEntrega`/`cPeriodo`); ao encontrar, monta um payload
  reduzido (`hDados["efetiva"]`) contendo **apenas** o serviço logístico e a janela de agenda
  escolhidos, pronto para ser enviado a `Efetiva_Shipping`/reserva. Se a resposta não tiver `"agenda"`
  (entrega padrão, não agendada), usa o primeiro serviço logístico retornado.
  Fonte: `lib_vtex.prg:3441-3490,6890-6934`.
- Também extrai dados de Cross Docking quando existentes: transportadora, prazo em dias não úteis,
  data prevista de entrega/coleta no CD de origem (`trsp_cross`, `diastran`, `dtprevtran`,
  `dtprevcol`). Fonte: `lib_vtex.prg:3492-3517,6936-6961`.
- `hDados["idReserva"]` só é considerado sucesso (`lRetorno := .t.`) se a API tiver retornado uma
  reserva válida (`hRetorno["reserva"]["idReserva"]` não vazio) — ou seja, o cálculo de frete
  **sempre gera uma reserva de capacidade logística** como efeito colateral, mesmo antes da
  confirmação final do pedido. Fonte: `lib_vtex.prg:3521-3529`.

### 3.3. Motor de entrega do canal "internet"/loja (fora do escopo detalhado)

`ganlib4.prg` contém um segundo conjunto de funções de agendamento de entrega usado pelo canal
tradicional (não-VTEX): `busca_agenda_entrega(cCep, dData, cFilialOrig, cIdCategoria,
nTamanhoFaixa)` (`ganlib4.prg:25456`), `trata_entrega(...)` (`ganlib4.prg:25530`) e
`trata_entrega_internet(...)` (`ganlib4.prg:28145`). Não foram lidas em profundidade neste
levantamento (fora do escopo de arquivos designados); **[INFERÊNCIA]** pelo nome e pela assinatura
(parâmetros de CEP, data-base, filial de origem, tamanho de faixa de agendamento), presume-se que
implementem uma lógica equivalente à de `Trata_Entrega_VTEX`, mas para o canal loja/carrinho web não-
VTEX. Recomenda-se leitura dedicada em levantamento futuro se o canal "internet" for necessário à
reescrita.

---

## 4. Integração M1 — habilitação e ativação de linha de celular (operadora "PriceZ")

"M1" é o nome do projeto/módulo de venda de aparelho celular com plano de operadora, integrado a um
provedor chamado **PriceZ** (aparentemente o BSS/OSS da operadora ou um agregador multi-operadora,
citado em comentários como "Vivo", "Claro", "Nextel", "TIM" — ver `M1_Vivo_Price`, `M1_Claro_Price`,
`M1_Nextel_Price`, `M1_TIM_Price` em `lib_m1.prg`). Toda a integração é **assíncrona via fila MQ**,
com mensagens de texto posicional (não JSON), muito similar ao padrão de `api-fastprime.prg`.

### 4.1. Ciclo de vida do pré-pedido M1

1. **Pré-pedido criado** (fora do escopo lido — presumivelmente originado no PDV/app ao vender um
   plano+aparelho), gravado em `M1_PRE_PEDIDO_CAB`/`M1_PRE_PEDIDO_IT`/`M1_PRE_PEDIDO_STATUS` com
   `CODSTATUS := "000"`.
2. Um operador (ou o app do vendedor) confirma o pré-pedido na tela `M1_PrePedido` (browse com teclas
   `ENTER`=gerar pedido GAN, `DEL`=cancelar, `F10`=ver pendências). Ao confirmar (`ENTER`), só é aceito
   se `Len(aErros) == 0` e `CodStatus == "000"`; chama `M1_Valida_Cliente` e, se ok, grava status
   `"002"` (`M1_Status_Integracoes(...,"002","P","A",...)`) e então `M1_IncluiPedidoGAN` (pedido
   novo) ou `M1_ValidaRefatPedido` (refaturamento de pedido já existente com NF).
   Fonte: `lib_m1.prg:1653-1682`.
3. `M1_IncluiPedidoGAN` cria os registros `FCARPED`/`FCARP_CP` (produto/chip) a partir dos itens do
   pré-pedido. Itens com prefixo `"GH"` (SKU de **habilitação**, sem produto físico) viram um registro
   de serviço avulso em `FRSERV_TMP` (`GSERV := "H"`, `GVRSERV := 0.01`) em vez de item de estoque.
   Fonte: `lib_m1.prg:3116-3186`.
4. **Checagem de estoque** por item físico (`TemEstoque`+`ValidaEstoqueProduto`); se faltar estoque em
   qualquer item: `"Produto <cod> esta Sem Estoque ! ^O Pedido nao sera Finalizado"` (tela) ou
   `"O produto <cod> esta sem estoque.\nO pedido nao sera finalizado."` (via API), o pré-pedido é
   marcado `CODSTATUS := "001"` (cancelado) e **cancela junto à PriceZ**
   (`EnviaPedCancPricez(..., "CANCELADO POR FALTA DE ESTOQUE", ...)`, com até 3 tentativas manuais ou
   automáticas conforme o canal). Se a PriceZ confirmar o cancelamento, o pedido GAN
   (`FCARPED`/`FCARP_CP`) é apagado. Fonte: `lib_m1.prg:3201-3298`.
5. **Se o pedido é só habilitação** (`lTemSoGH`, todos os itens com prefixo `"GH"`), depois de
   confirmar estoque (que não se aplica) o sistema marca status `"030"` e chama
   `EnviaHabilitaAparelhoPriceZ` (até 3 tentativas), atualizando o status para `"030"` (sucesso) ou
   `"033"` (falha) conforme o retorno `[E]` da mensagem MQ. Fonte: `lib_m1.prg:3300-3367`.

### 4.2. Mensageria MQ — Habilitação do aparelho (`EnviaHabilitaAparelhoPriceZ`)

- Filas: `QL.ENABLEDDEVICE.GAN.ESB.ASYNC.IN` (put) / `QL.ENABLEDDEVICE.ESB.GAN.ASYNC.IN` (get).
- Formato da mensagem enviada:
  `[H]enableDeviceProvider.xhb|enableDeviceProvider.xhb|user|<datahora ESB>|V1` seguido de
  `[I]SystemContext|OrderIDProvider|OrderIDLegacy|OrderID|IMEIMain|ContractNumber|ICCIDMain|SKUMain|PedidoOriginal|DataEntrega`
  e, para cada chip adicional do pedido, uma linha
  `[LCC]ICCID_Chip|SKU_Chip`. O campo `DataEntrega` só é incluído se `Regua("_M1_ENVDTENTREGA") ==
  "SIM"`. Fonte: `lib_m1.prg:5035-5090,5240-5282`.
- Resposta esperada: `[E]<0 ou código de erro>|Mensagem|DetalheMsg` — `0` = sucesso.
  `cRetornoHab`/`cMsgRetorno` recebem o código e a mensagem+detalhe concatenados.
  Fonte: `lib_m1.prg:5066-5070,5325-5338`.
- Se o pedido for **refaturamento** de um pedido M1 já habilitado (`M1_IdContrato` detecta
  `lPedRefat`), **antes de reenviar a habilitação** o sistema envia uma ativação de "pedido
  refaturado" para o pedido original (`EnviaAtivacaoAparelhoPriceZ(...,"1","PEDIDO REFATURADO")`) e
  atualiza o vínculo de ICCID entre o pedido original e o novo (`M1_AtualizaIccidPedRefat`).
  Fonte: `lib_m1.prg:5232-5238`.
- Rastreio do pedido no caixa: `GAN_Monta_String_Track_Caixa(..., "T00163", ...)` — código de
  tracking "Em processo de habilitação junto à operadora" (texto deduzido do contexto, o literal
  exato de `T00163` não está no arquivo lido). Fonte: `lib_m1.prg:5309-5311`.

### 4.3. Mensageria MQ — Ativação do aparelho (`EnviaAtivacaoAparelhoPriceZ`)

- Filas: `QL.ACTIVEDEVICE.GAN.ESB.SYNC.IN` (put) / `QL.ACTIVEDEVICE.ESB.GAN.SYNC.IN` (get) — **fila
  síncrona**, diferente da habilitação (assíncrona).
- Mensagem enviada:
  `[H]activeDeviceProvider.xhb|...` seguido de
  `[I]SystemContext|OrderIDProvider|OrderIDLegacy|OrderID|InvoiceReturn|StatusCode|StatusDescription`.
  `StatusCode` default é `"0"` (sucesso) a menos que explicitamente informado outro código (ex.: `"1"`
  para "PEDIDO REFATURADO"). Fonte: `lib_m1.prg:5668-5752`.
- **Disparo automático pós-faturamento**: em `api-billing-invoice.prg:1003-1006`, assim que a NF de
  venda é emitida com sucesso para um pedido identificado como M1 (`lPedidoM1`), o sistema chama
  `API_EnviaAtivacaoAparelhoPriceZ` — ou seja, **a ativação da linha telefônica junto à operadora só é
  disparada depois que a nota fiscal do aparelho é emitida**, não no momento da venda em si.
- **Retorno da ativação** é tratado por `m1_return_enabledevice.prg` (arquivo separado, MQ listener
  dedicado — apesar do nome sugerir "habilitação", trata o retorno de **ambos** habilitação e
  ativação; ver §4.4), com até 4 tentativas de reenvio em caso de código `"10"` (retry) e aguardando 5
  segundos entre tentativas (`InKey(5)`). Fonte: `m1_return_enabledevice.prg:241-263`.

### 4.4. Retorno assíncrono de habilitação (`m1_return_enabledevice.prg`)

- Fila de entrada: `GET_MQ_RETURNENABLEDDEVICE_ESB_GAN_M1()`; fila de saída (ACK):
  `GET_MQ_RETURNENABLEDDEVICE_GAN_ESB_M1()`.
- Formato: `[H]`/`[I]` (dados de habilitação: PriceZ|OrderIDProvider|OrderIDLegacy|OrderID|IMEI|
  ICCIDMain|PhoneNumberMain|ContractNumber|BaseValue|StatusCode|StatusDescription|SKUMain) / `[LCC]`
  (lista de ICCID de chips adicionais) / `[E]` (mensagem de erro) / `[RO]` (número do pedido na
  provedora). Fonte: `m1_return_enabledevice.prg:102-114`.
- Ao processar: atualiza `M1_PLANOFAMILIA` (marca qual linha é a principal, grava número de linha,
  contrato e data de habilitação), atualiza `M1_PRE_PEDIDO_IT.BASECOMISSAO` com o valor-base de
  comissão devolvido pela PriceZ. Se o vendedor for elegível (`M1_ValidaVendedorM1`), recalcula a
  comissão do serviço `GCOMISV` usando `M1_CalcPercComis("HABILITACAO", data, @percentual)`.
  Fonte: `m1_return_enabledevice.prg:395-471,314-331`.
- **Se `StatusCode == "0"`** (habilitação aprovada): status do pré-pedido vira `"031"`; se o pedido
  for "somente plano" (`M1_EhSomentePlano`), grava observação em `TEFSITE->obs` **"M1 – Habilitacao
  Somente Plano OK"** e ocorrência `"SOMENTE PLANO-HABIL.REALIZADA COM SUCESSO"`; senão ocorrência
  `"HABILITACAO REALIZADA COM SUCESSO"`.
- **Se `StatusCode != "0"`** (habilitação reprovada pela operadora):
  - Se a tabela de venda é de e-commerce (`Regua("_TAB_ECOM")`): **não cancela o pedido**, apenas
    marca status `"032"` e ocorrência `"SOMENTE PLANO-HABIL.REPROV.PELA OPERADORA/<motivo>"` (ou
    variante "HABILITACAO REPROVADA..."), e **dispara e-mail** ao(s) endereço(s) de
    `M1_Email_Falha_Habilitacao()` com o assunto **"PEDIDO M1 - HABILITACAO REPROVADA PELA
    OPERADORA"**, corpo: `"Pedido ..........: <emp.fil.ped.tab>"` + `"Motivo (Pricez) .: <motivo>"`.
  - Se for pedido de **loja** (não e-commerce): status `"021"` e **cancela o pedido GAN**
    (`Despackped` + apaga `FCARPED`), libera o IMEI reservado em `HEX_EST`, ocorrência
    `"PENDENTE DE CANCELAMENTO"`.
  Fonte: `m1_return_enabledevice.prg:493-555`.
- Retorno do **caso "somente plano"** (fluxo separado no `Main()` do MQ listener, código de negócio
  distinto — CH0120804): se `cStatusCode == "0"`, atualiza `FCPED_CEL->LCONTRATO`, calcula comissão de
  ativação (`M1_CalcPercComis("HABILITACAO",...)`), **envia diretamente a ativação do aparelho**
  (`EnviaAtivacaoAparelhoPriceZ`) com retry (até 4 tentativas, código `"10"` = retry após 5s), e
  registra tracking `"T00565"` (sucesso) ou `"T00009"` (falha na ativação). Se `cStatusCode != "0"`,
  registra tracking `"T00164"` ("Habilitacao Improcedente") e tenta cancelar o pedido junto à PriceZ
  com o motivo **"PEDIDO SOMENTE PLANO NAO HABILITADO PELA PRICEZ"**; se confirmado, apaga os
  registros de `M1_PRE_PEDIDO_STATUS`/`M1_PRE_PEDIDO_CAB`/`M1_PRE_PEDIDO_IT` e registra tracking
  `"T00600"` ("Pedido Cancelado"). Fonte: `m1_return_enabledevice.prg:216-313`.

### 4.5. Status de pré-pedido M1 — não hardcoded

Os textos descritivos de cada `CODSTATUS` (ex.: `"000"`, `"001"`, `"002"`, `"021"`, `"030"`-`"033"`,
`"040"`/`"041"`, `"050"`) **não estão no código-fonte**: são armazenados na tabela
`M1_STATUS_PRE_PEDIDO` (colunas `DESCRSTATUS`, `RESOLPRICEZ`) e consultados por `M1_DescStatus`.
**[INFERÊNCIA]** os significados de cada código descritos acima (ex.: "030 = habilitação enviada
com sucesso") foram deduzidos do contexto de uso no código, não de uma leitura direta da tabela
`M1_STATUS_PRE_PEDIDO` (fora do escopo de arquivos `.prg`). Fonte: `lib_m1.prg:1771-1795`.

### 4.6. "Somente Plano" (`M1_EhSomentePlano`)

Determina se um pedido M1 é venda **apenas do plano** (sem aparelho/chip): busca os itens do
pré-pedido em `M1_PRE_PEDIDO_IT`; se houver mais de 1 item, não é "somente plano"; se houver
exatamente 1 item e o código **não** começar com `"GH"`, é tratado como **erro de cadastro** —
`"ERRO: Codigo Invalido <código>. "`; se não encontrar nenhum item, `"ERRO: Item do Pre Pedido Nao
Encontrado."`; se o pedido do site não for localizado em `TERRALIB`, `"ERRO: Nao encontrado pedido no
GAN. "`. Também sincroniza, quando encontra itens por `NUMPREPEDIDOSITE` mas sem `NUMPEDGAN`/`FILPEDGAN`
preenchidos, os três registros relacionados (`M1_PRE_PEDIDO_IT`/`_CAB`/`_STATUS`) com o pedido GAN
definitivo. Fonte: `lib_m1.prg:13187-13276`.

---

## 5. Integração VTEX — pedidos, faturamento e rastreio

`lib_vtex.prg` (11.150 linhas) é o maior arquivo do sub-tema. Cobre a importação de pedidos vindos da
VTEX via MQ, o de-para GAN↔VTEX, o envio de status de pedido de volta à VTEX e uma quantidade grande
de funções auxiliares de checkout/estorno específicas do fluxo VTEX (gift card, boleto, promissória,
buyback, split de pedido). Dada a extensão, este levantamento cobriu em profundidade apenas as partes
diretamente ligadas a agendamento/entrega/status; as demais funções (ex.: `RegistraVenda_3P`,
`Cancela_Cartao_3P`, `PedidosSplitValidos`, `GetComunicacaoJitter`) foram apenas catalogadas pelo nome
via grep (`lib_vtex.prg`, lista de funções) e **não tiveram o corpo lido** — candidatas a um
levantamento futuro dedicado a "VTEX / checkout / cancelamento" se necessário.

### 5.1. Importação de pedido (`ProcMSG_Order_VTEX`)

- Mensagem MQ de texto posicional (não JSON), com tags de linha: `[H]` (cabeçalho), `[CLI]` (dados do
  cliente — CPF/CNPJ/nome/e-mail/nascimento/endereço), `[ORD]` (dados do pedido), `[PG]`/`[PGL]`
  (pagamento e parcelamento, com variante `v3` sem `[AD]`/`[MP]` e `v4` com endereço de cobrança e
  indicador "múltiplos cartões" embutidos na própria linha `[PG]`), `[ITE]` (um por item do pedido),
  `[STO]` (dados de estoque/CD), `[NFL]` (dados de nota fiscal). Cada tag tem uma contagem mínima de
  campos esperada (`H_CountMax`, `CLI_CountMax` etc., definidas em include não lido); divergência gera
  erro de log `GeraLogProcESB` com código como `"ORDER-1013"` ("TAG [H]: DIVERGENCIA NA QUANTIDADE DE
  CAMPOS"). Mensagens genéricas de formato inválido: `"ORDER-1010"` (mensagem vazia), `"ORDER-1011"`
  (falta header), `"ORDER-1012"` (menos de 8 tags). Fonte: `lib_vtex.prg:42-166`.
- Este parser é usado tanto para pedidos VTEX quanto (pelo nome das variáveis e comentários "Projeto
  MarketPlace"/"RFS16084") para outros marketplaces genéricos integrados pelo mesmo ESB —
  **[INFERÊNCIA]** o formato de mensagem `[H]/[CLI]/[ORD]/...` parece ser um padrão comum do ESB da
  Fast Shop para "pedido de canal externo", não exclusivo da VTEX.
- `GravaMSG_Order_VTEX` (723 linhas, não lida em profundidade) é a função que efetivamente materializa
  o pedido GAN a partir do array já parseado por `ProcMSG_Order_VTEX`.

### 5.2. Tabela de de-para GAN↔VTEX (`PEDIDO_VTEX`)

`GeraPedidoGANxPedidoVTEX` grava/atualiza um registro por pedido VTEX em `pedido_vtex`, com campos:
empresa/filial/pedido/tabela GAN, e-mail, afiliado VTEX, conta VTEX, pedido do seller (split/
marketplace), valor total do pedido VTEX, indicadores de múltipla remessa e venda futura, o JSON
completo do app do vendedor (`json_app`, truncado a 4000 caracteres, ou salvo à parte via
`Salva_Json_APP` se a régua `_VTEX_JSON_APP` estiver ativa), ID de venda "DEP" (**[INFERÊNCIA]**
provavelmente "Direct Export Program"/venda direta de fábrica — significado exato não confirmado),
ID Apple (programa de troca Apple?), data de expedição, código do vendedor, ID Anymarket e o JSON de
split do pedido. Até 4 IDs de promissória podem ser vinculados ao mesmo pedido site
(`idpromissoria_pg1..pg4`). Fonte: `lib_vtex.prg:4598-4720`.

`validaPedidoVtex(cPedSite, cPedVtex)` previne duplicidade de integração — dado um pedido já
existente em `pedido_vtex`, verifica three condições e retorna a primeira mensagem que bater:
`"Servico Prime ja integrado no GAN"` (existe `FRSERV` com `GSERV='X'` e mesmo `gpedsite`),
`"Pedido 3P ja integrado no GAN ( MP_PEDIDO )"` (+ `"Possui Contabilizacao ( TB_PEDIDOS_3P e
FRSERV )"` se também achar `GSERV='P'`), ou `"Servico sem vinculo ja integrado no GAN"` (existe
`FRSERV` avulso — `GNF=999999` — não listado na régua `_TPSERV_PRB034` de exceções). É chamado antes
de processar pagamento de assinatura Fast Prime vinda da VTEX (ver §1.2) e, pelo comentário no
código, foi criado para cobrir simultaneamente três bugs de duplicidade (MELH027/MELH026/MELH022).
Fonte: `lib_vtex.prg:4832-4880`.

### 5.3. Rastreio de status do pedido (`Update_Tracking_VTEX` + `statusvtex.ch`)

- A máquina de estados VTEX↔GAN é definida inteiramente em `statusvtex.ch` (include, lido na
  íntegra): 19 status internos (`VTEX_Status_*`, códigos texto `"10"` a `"91"`) mapeados em duas
  tabelas:
  - `hVTEX_CodeTracking`: de-para do **código de tracking interno do GAN** (`T00001`, `T00020`,
    `T00160`, `T00171`, `T00985`, `T00182`, `T00200`, `T00202`, `T00560`, `T00566`, `T00982`,
    `T00590`, `T00604`, `T00600`, `T00605`, `T01002`, `T01004`, `T01005`) para o status VTEX
    correspondente.
  - `hVTEX_Status`: de-para do status VTEX para o `code` textual esperado pela API VTEX
    (`order-created`, `payment-pending`, `payment-approved`, `start-handling`, `invoiced`,
    `dispatched`, `delivered`, `canceled`, `canceled-requested`, `canceled-marketplace`, `refund`) e o
    nome da função GAN que efetivamente dispara o envio (`postOrderStatusVTEXApproved`,
    `...Handling`, `...Invoice`, `...Dispached`, `...Delivered`, `...Cancel`, `...Refund`). Quando
    `"function"` está vazio, o status é apenas informativo — **não é reenviado à VTEX**.
  Fonte: `statusvtex.ch:1-65`.
- `Update_Tracking_VTEX(nIdMsgReproc, cPedidoSite, cPedidoGAN, cStatusID, dData, cHora, ...)`:
  - Se `cStatusID` não estiver mapeado em `hVTEX_CodeTracking`, ou o status resultante não tiver
    `"function"` definida em `hVTEX_Status`, a chamada é ignorada silenciosamente (early exit).
  - Ignora silenciosamente pedidos que pertencem a `MP_PEDIDO` (marketplace de terceiros —
    tratados por outro fluxo).
  - Localiza o pedido em `TERRALIB` (ativo) ou, se não achar, em `TERRAINHD_ARQ`/alias auxiliar
    `ATERRALIB` (arquivado/cancelado).
  - **Idempotência por avanço de estado**: se `cStatusAtual >= cStatusNovo` (comparação textual dos
    códigos), a chamada não reenvia nada — exceto o caso específico de
    `VTEX_Status_DispachedTrackingNumber` (código de rastreio despachado), que é sempre reenviado
    mesmo se repetido, para permitir atualizar o número de rastreio.
  - Se o status novo é maior que o atual, **envia todos os status intermediários faltantes em
    sequência** até alcançar o solicitado (`Do While cStatusAtual < cStatusNovo`), garantindo que a
    VTEX nunca "pule" etapas da máquina de estados.
  - Para pedidos **sem** vínculo VTEX (`!lPedidoVTEX`), o envio só ocorre se a régua
    `_VTEX_MSG_STATUS_GAN` estiver ativa, e sempre reenvia (sem checagem de idempotência), pois "não
    há controle sobre os status já enviados" (comentário no código).
  Fonte: `lib_vtex.prg:5240-5357+` (corpo completo do `Do Case` de envio por status não foi lido).

### 5.4. Vínculo com o agendamento de entrega/instalação

O pedido VTEX que envolve serviço (instalação, assinatura Fast Prime) usa os mesmos mecanismos
descritos em §1 e §2: a NF de serviço de um pedido VTEX aciona `Update_Tracking_VTEX_Service` com os
status `VTEX_Status_StartHandling` → `VTEX_Status_ServiceInvoice` → `VTEX_Status_ServiceFinished`
(ver `api-fastprime.prg:785-789`); e o `postBillingInvoice`/`postBillingInvoice_v2` aplica o mesmo
gate `validaAgendaInstal` independentemente da origem do pedido ser VTEX ou app do vendedor, desde
que o canal informado (`systemSource`) seja `"APP-VENDEDOR"`.

---

## 6. Ativação de cartões POSA (produto pré-pago / conteúdo digital)

"POSA" (não expandido no código lido) é um cartão/produto pré-pago (ex.: crédito de conteúdo digital,
gift card de terceiro) vendido como um serviço tipo `"K"` (`FRSERV_TMP->GSERV = "K"`, SKU com prefixo
`"GK"`). É ativado junto a um provedor externo por meio de `MQOperacaoPosa` (`ganlib4.prg:72404`,
corpo não lido em profundidade). Os pontos de integração lidos:

- `validaPosa(cShoppingCartId, aErro)` / `ativaPosa(cChavePedido, cShoppingCartId, nCx, aErro)`
  (`api-billing-invoice.prg:2402-2563`): varrem os itens do carrinho VTEX (via
  `getShoppingCartMQ`) procurando SKUs com prefixo `"GK"`; para cada `posaCardId` do item, chama
  `MQOperacaoPosa("A", cartão, valor de referência, certificado, empresa, filial, caixa, @código de
  erro, ..., usuário)`. Existe uma flag `_LIGAPOSAVIRTUAL` (régua) que, quando ativa, **pula a
  chamada MQ de ativação síncrona** (POSA "virtual", tratado por outro fluxo assíncrono/reserva —
  **[INFERÊNCIA]**, não detalhado no código lido).
- **Tabela de erros de ativação** (`SWITCH nCodErro`), todas prefixadas `"Erro na ativacao <iab>: "`:
  `18`→"Cartao invalido.", `21`→"Valor incorreto.", `30`→"Cartao ja ativado.", `31`→"Cartao com
  status desativado.", `38`→"Cartao já foi resgatado pelo cliente dentro do provedor.",
  `43`→"Cartao invalido.", `46`→"Cartao desativado com sucesso." (mensagem de sucesso usada em
  contexto de erro — **possível bug de cópia/colagem**, sinalizar para validação humana), `91`→
  "Provedor de conteudo com instabilidade. Tente novamente mais tarde.", default→"Erro desconhecido.".
  Fonte: `api-billing-invoice.prg:2471-2497,2515-2541`.
- `validaPosa` é chamada como gate de faturamento (`postBillingInvoice`, canal APP-VENDEDOR) sempre
  que o pedido tem item `FRSERV_TMP` de chave `+"K"`, análogo ao gate de agendamento de instalação.
  Fonte: `api-billing-invoice.prg:572-580`.
- `ativaPosa` também é chamada **depois** do faturamento efetivo, por item, dentro do loop principal
  de `postBillingInvoice` (`api-billing-invoice.prg:964`).
- `calcServices` soma o valor de itens tipo `K` isoladamente em `hValServ["POSA"]` (ver §2.7), somado
  ao total do pedido para fins de conferência de pagamento recebido.

---

## 7. Integração financeira de marketplace / 3P (`api-fmso2.prg`)

Apesar do nome do arquivo ("FMSO2"), o próprio código se identifica internamente como **"FMS3P"**
(`sen_nome := "FMS3P"`) e a fila usada é `QL.SENDERFINANCIALMANAGEMENTMKT.*` — ou seja, é o receptor
de eventos **financeiros de marketplace (venda/repasse de vendedor terceiro "3P")**, não um processo
de agendamento. Estruturalmente é o mesmo esqueleto `Main()` de `api-fastprime.prg`/
`api-fastsignature.prg`, mas roteia pelo `Event.TypeID` para três operações:

- `"SALE"` ou `"CANCEL"` → valida (`fValPed3PSale`) e processa (`PostSale3P`) uma venda/cancelamento
  de pedido 3P.
- `"TRANSFER"` → valida (`fValPed3PTransf`) e processa (`PostTransf3P`) um **repasse financeiro**
  entre GAN e o seller/marketplace (ex.: repasse do valor da venda ao vendedor terceiro).
- Nenhum outro `TypeID` é tratado (silenciosamente ignorado, sem gravar erro explícito — apenas não
  cai em nenhum dos `If`/`ElseIf`).
Fonte: `api-fmso2.prg:147-183`.

- Antes do parse, a mensagem passa por `LimpaCar(RemoveAcento(cMessage_p))` — remove acentuação e
  caracteres especiais do JSON recebido antes de decodificar, o que é incomum (JSON normalmente não
  deveria precisar dessa limpeza) e **pode indicar problema de encoding na origem** — sinalizar para
  validação humana se causar truncamento de nomes com acento. Fonte: `api-fmso2.prg:139-142`.
- Respeita uma "hora de pausa" (`HoradePausa()`, `api-fmso2.prg:1776`, corpo não lido) e o bloqueio
  geral do sistema (`GanBloqueado()`) antes de processar cada mensagem, com até
  `Max(3, Regua("_APIFMSO2_MAXTRY"))` tentativas. Fonte: `api-fmso2.prg:12,59-72`.
- Todas as três operações (`PostSale3P`, `fValPed3PSale`, `fValPed3PTransf`, `PostTransf3P`) têm corpo
  extenso (linhas 299-1762) **não lido em profundidade** neste levantamento — fora do foco de
  agendamento/M1/VTEX/billing definido para esta tarefa; se a reescrita precisar do detalhe de
  contabilização de marketplace, recomenda-se levantamento dedicado.

---

## 8. Integrações "Site" fora do fluxo VTEX

Dois arquivos do escopo tratam de integração com "o site" mas **não** com a VTEX especificamente — são
remanescentes de um modelo de e-commerce anterior/paralelo (provavelmente pré-migração para VTEX, ou
um sistema de nicho ainda em uso):

### 8.1. Lista de Casamento (`export2site.prg`)

Não é agendamento nem M1/VTEX — é a exportação da **Lista de Casamento (LC)**, um módulo de lista de
presentes de casamento, para o site via **web service XML** (`GeraXML`, definida em `ganlib3.prg`,
não lida neste levantamento). Fluxo: operador informa o número da lista (`BCODLST`), confirma a
exportação, e o sistema:
1. Exporta o cabeçalho da lista (`GeraXML(1, nCodLst, ...)`).
2. Para cada item de `LSTCASAM`, gera/atualiza um "código sequencial geral" (`GeraId("CODLCSEQ")`) e
   exporta o item (`GeraXML(2, ...)`).
3. Para serviços vinculados à lista (`FRSERV->GTAB == "LC"`), faz o mesmo tratamento de sequência e
   exportação, com uma chamada adicional de `GeraXML` com um parâmetro extra `.T.` no final
   (provavelmente sinalizando "é serviço").
4. Confronta créditos: `VerificaCreditosSite` reconcilia `TCREC` (contas a receber/crédito do
   cliente) com `TSITECRED` (créditos disponíveis para uso no site), recalculando valor disponível
   (`nVlDisp`, créditos não usados/bloqueados) vs. indisponível (`nVlIndisp`, já usado ou bloqueado)
   por documento de devolução, e grava/atualiza o registro em `TSITECRED` com `RSTATUS1 = "D"`
   (disponível) ou `"I"` (indisponível/zerado).
5. `VerificaDevolucoes` varre itens da lista ainda sem NF de devolução vinculada (`NNFDV=0`) e, se
   encontrar a NF de devolução (total via `FRSAID->snfentr`, ou parcial via `FRSDV`), atualiza
   `LSTCASAM` e reexporta o item via `GeraXML`.
Fonte: `export2site.prg:11-271,300-654`.

### 8.2. Liberação de devolução bloqueada do site (`libdevpedsite.prg`)

Tela de operador para **liberar créditos de devolução bloqueados pelo site** (`TCREC->RUSERBX ==
"BLOQ.SITE"`), usada quando uma devolução vinculada a um pedido Admin (site) precisa ser destravada
manualmente. Regras:
- Só aceita pedidos da **tabela `"LC"`**: `"Voce nao pode liberar devolucoes da tabela: <tab> ^Essa
  rotina atende somente pedidos da tabela LC"`.
- Pedido cancelado (`terralib->tstatus == "03"`): `"Esse pedido ( <ped> ) foi cancelado devido alguma
  inconsistencia !"`.
- Pedido sem devolução como forma de pagamento (`fcpgmult->pvr1=0 .or. pvr2=0`): `"Esse pedido ( <ped>
  ) nao utiliza devolucoes ^como forma de pagamento !"`.
- **Se o banco do TEF do pedido estiver na lista restrita** `_53_56_` (faturamento automático),
  exige **senha gerencial** (`SessionSecurity():GetAuthentication`) antes de prosseguir:
  `"Esse pedido pertence ao faturamento automatico, somente ^o perfil gerencial pode liberar as
  devolucoes !"`.
- Ao confirmar a liberação de cada NF de devolução marcada (`#`), verifica novamente se não foi usada
  em outro movimento de caixa (`TLOJMOV`) antes de chamar `BloqDesBloqDev(..., "L", ...)` (libera).
- Ao final, envia por e-mail (`Ger_Email`) o relatório de liberação para a lista de destinatários da
  régua `_EMAIL_LIBDEVPEDSITE` (com sufixo `@fastshop.com.br` adicionado automaticamente a cada nome).
Fonte: `libdevpedsite.prg:2-313`.

Uma segunda tela no mesmo arquivo, `LiberaDvSite` (chamada quando o pedido Admin não é localizado),
permite localizar a devolução diretamente por filial/número/série/tabela/cliente/tipo e liberá-la sem
passar pelo pedido Admin, com as mesmas checagens de "devolução não está bloqueada pelo site"
(`"Devolucao nao esta bloqueada pelo SITE"`) e "já baixada" (`"Devolucao ja baixada, NAO POSSO
liberar"`). Fonte: `libdevpedsite.prg:317-544`.

---

## 9. Arquivos do escopo sem relação com este sub-tema (confirmado por grep)

Os arquivos abaixo foram explicitamente listados no escopo da tarefa, mas **grep dirigido não
encontrou nenhuma ocorrência** de `AGENDASERV`, `AGENDANFCP`, `FMP`, `FMPBEM`, `VTEX`, `M1_`, `PriceZ`
ou `agenda` (exceto rótulos de menu sem lógica) em seu conteúdo — portanto não têm relação
substantiva com agendamento de serviço/entrega ou com as integrações M1/VTEX/billing:

- **`internet.prg`** (6.534 linhas) — nenhuma ocorrência de qualquer palavra-chave do escopo
  (`GDTAGENDA`, `scheduleDate`, `osNumber`, `GI_AGENDA`, `API_ConsultaDadosOS`,
  `GI_BuscaStatusAgenda`, `VTEX`, `M1_`, `PriceZ`). A única correspondência de `fmpbem` encontrada é
  um comentário de migração Oracle sem relação funcional (`internet.prg:4444`). **Não documentado.**
- **`corretor_nfe.prg`** (3.101 linhas) — zero ocorrências das mesmas palavras-chave. **Não
  documentado.**
- **`api-order-srv.prg`** — já lido em levantamento anterior (módulo trocas/cortesia); grep confirmou
  zero ocorrências de `AGENDASERV`/`AGENDANFCP`/`FMP`/`FMPBEM` neste sub-tema. **Não relido.**
- **`ss_gan_gc_importa.prg`** (3.407 linhas) e **`ss_gan_menu_plantao.prg`** (1.829 linhas) — zero
  ocorrências de qualquer palavra-chave do escopo. **Não documentados.**
- **`ss_gan_menu_perfil.prg`** (2.135 linhas) — é um arquivo de **definição de menu de tela** (rótulos
  de opção), sem lógica de negócio. Contém apenas os **textos** de menu "AGENDAMENTO DE ENTREGAS"
  (opção de suprimentos/compras — agendamento de **carga de fornecedor** no CD, não entrega ao
  cliente), "ENTREGA PROGRAMADA", "Relatorio de agendamentos", "Relatorio de Agenda",
  "VER INSTALACAO/ENTREGA PROGRAMADA" (`ss_gan_menu_perfil.prg:692,727,768`) — meros rótulos que
  apontam para rotinas definidas em outros arquivos (prováveis candidatas: `ganlib3.prg`/`ganlib4.prg`,
  já parcialmente cobertas acima). **Não documentado como regra de negócio**, apenas citado para
  registro de que o arquivo foi inspecionado.

---

## 10. Pontos que exigem validação humana antes da reescrita em Java

1. **Migração legado → API (`GI_NovaAgenda`)**: praticamente toda a lógica de agendamento de
   instalação legada (`FAGINST`/`FAGLOG`, `ValidaReagendamento`, `F_BloqueioAgenda`,
   `HorarioCorteAgendamento`) está sendo progressivamente **desligada** em favor de um motor por API
   cujo código-fonte (`lib_serv.prg`) **não foi lido neste levantamento** (fora do escopo definido).
   Antes de reimplementar o agendamento de instalação em Java, é indispensável ler `lib_serv.prg`
   (funções `GI_NovaAgenda`, `GI_AGENDA_VIA_API`, `GI_BuscaStatusAgenda`, `API_ConsultaDadosOS` e
   demais `GI_*`) para saber se a regra a portar é a legada (ganlib3) ou a nova (API) — **hoje
   convivem as duas**, e qual delas está ativa em produção depende de parâmetro de régua não
   confirmado neste levantamento.
2. **Cancelamento de assinatura Fast Prime/Fast Signature além de 7 dias**: o código simplesmente
   **não faz nada** (`return nil` sem gravar cancelamento nem notificar erro) quando o pedido de
   cancelamento chega com mais de 7 dias da venda. Não está claro se isso é intencional (a
   cobrança seguinte simplesmente não ocorre e o "cancelamento" é tratado por outro fluxo) ou uma
   lacuna funcional. Confirmar com o time de negócio antes de portar esse comportamento.
   Fonte: `api-fastprime.prg:1310-1313`, `api-fastsignature.prg:1122-1129`.
3. **Estorno pró-rata de assinatura zerado**: todas as variáveis de cálculo de estorno proporcional
   (`nVlrCred`, `nIOFPremioRestituicao`, `nValProRata`, `nEncargo`) estão hardcoded em `0` com o
   cálculo real comentado/desativado no código (`CalcPremioRestituicao`, `CalcIOFPremioRestituicao`).
   Ou seja, **hoje todo cancelamento dentro da janela de 7 dias gera reembolso integral**, sem
   desconto de dias usados nem IOF. Confirmar se este é o comportamento correto ou resquício de
   simplificação temporária. Fonte: `api-fastprime.prg:1319-1322`.
4. **Mensagem de erro de POSA código 46** (`"Cartao desativado com sucesso."`) está associada a um
   `nCodErro` tratado como falha (entra no `SWITCH` de erros e seta `lRet := .f.`), mas o texto da
   mensagem descreve um sucesso — muito provavelmente um erro de cópia/colagem no código-fonte
   original. Confirmar o significado real do código 46 junto ao provedor de POSA antes de portar a
   mensagem. Fonte: `api-billing-invoice.prg:2490-2492,2534-2536`.
5. **`api-fastsignature.prg` não é assinatura digital de documento**: o nome do arquivo e da fila MQ
   (`QL.APIFASTSIGNATURE.*`) sugere fortemente "assinatura eletrônica", mas o conteúdo é uma segunda
   linha de **assinatura recorrente paga** (mesma mecânica do Fast Prime, produto de serviço tipo
   `"SF"`). Antes de nomear a entidade equivalente em Java, confirmar com o time de negócio **qual é
   o produto comercial real** vendido sob este nome — este levantamento não encontrou nenhuma menção
   a certificado digital, assinatura eletrônica de contrato ou similar no código lido.
6. **`api-fmso2.prg` — encoding da mensagem recebida**: a limpeza de acentos/caracteres especiais
   antes do parse JSON (`LimpaCar(RemoveAcento(cMessage_p))`, `api-fmso2.prg:140`) é incomum para um
   payload JSON e pode mascarar problemas de charset na origem (ex.: nomes de clientes/produtos com
   acento sendo corrompidos silenciosamente). Validar com uma amostra real de mensagem antes de
   assumir que a normalização é inofensiva.
7. **Escopo não coberto por falta de tempo/orçamento de leitura**: `GravaMSG_Order_VTEX` (723 linhas,
   criação efetiva do pedido GAN a partir da mensagem VTEX), `ProcMSG_Billing_VTEX`/
   `GravaMSG_Billing_VTEX` (faturamento vindo da VTEX), `RegistraVenda_3P`, `Cancela_Cartao_3P`,
   `PedidosSplitValidos`, `PostSale3P`/`PostTransf3P` (marketplace financeiro) e as funções de entrega
   do canal "internet" (`busca_agenda_entrega`, `trata_entrega`, `trata_entrega_internet` em
   `ganlib4.prg`) foram apenas localizadas por assinatura/grep, **não lidas em profundidade**. Se a
   reescrita precisar desses fluxos específicos, é necessário um levantamento dedicado.
