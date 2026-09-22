# Fase 2 — Regras de Negócio: Cálculo de Frete e Agendamento de Entrega

> Sub-tema do domínio de dados já mapeado em
> [data-model/10-precos-frete-parametros.md](../data-model/10-precos-frete-parametros.md) (`ETABFRETE`,
> `FRETES`, `AGE_DET`). Este documento reconstrói o **comportamento** (não apenas a estrutura) lendo o
> corpo das funções relevantes em `gi_rel_os.prg` (lido por inteiro), `gan_5d.prg` (função `TRANS1`/
> `trans1_1`, região 38654-40010, lida em profundidade) e as funções de cálculo/CRUD de frete em
> `ganlib1.prg`, `ganlib2.prg`, `ganlib3.prg`, `ganlib4.prg` e `ganlib5.prg`, localizadas por grep de
> declarações `FUNCTION`/`STATIC FUNCTION` e de uso de `etabfrete->`/`fretes->`.
>
> `gan_5d.prg` **tem** relação direta e central com frete (é o coração do módulo "Fatura de Frete
> a Pagar"). `lib_supply.prg` **não tem** nenhuma relação com frete — grep por `etabfrete->`/`fretes->`
> não retornou nenhuma ocorrência nas suas 642 linhas; não foi lido em detalhe por não pertencer ao
> escopo. `gi_rel_os.prg` tem relação apenas **temática/de nome** com o domínio (usa a tabela temporária
> `AGE_DET`, também usada em `ETABFRETE`/`FRETES`'s domínio de dados), mas seu propósito de negócio real
> é a extração de relatório de **agendamento de instalação de serviços (GI — Garantia Integral)**, não
> cálculo de frete de transporte de mercadoria — ver seção dedicada abaixo.

## Visão geral do domínio

O GAN trata frete em **dois fluxos de negócio completamente distintos**, que compartilham apenas o
nome "frete":

1. **Frete cobrado do cliente na venda** — quanto a Fast Shop cobra do cliente para entregar a
   mercadoria. Parametrizado em `ETABFRETE`, calculado por `CalcFret()`/`CalcFret_IFRS15()`, e gravado
   no pedido de venda (`FCARPED->CVRFRET` e `FCARPED->CVRFRETCTB`).
2. **Frete pago à transportadora** — o valor que a Fast Shop paga à transportadora terceirizada pelo
   transporte já realizado, com base na fatura que a transportadora emite. Controlado pela tabela
   `FRETES` (alias físico da tabela é referenciado no código como `FRETES`, mas o objeto real de
   migração Oracle é citado como `TFRETES` — ver observação na seção correspondente), com título a
   pagar gerado em `TCTP`. Fluxo operado pelas rotinas `TRANS1`/`trans1_1` a `trans1_5` em `gan_5d.prg`.

Esses dois fluxos não se cruzam diretamente no código: o primeiro é executado durante o fechamento do
pedido de venda (frente de caixa/pedido); o segundo é uma rotina financeira/contas-a-pagar executada
pelo setor de logística/financeiro ao receber a fatura física da transportadora.

---

## 1. Cálculo do frete cobrado do cliente

### 1.1 Parametrização e cascata de busca em ETABFRETE

A existência e os parâmetros do frete para um pedido são resolvidos por
`ExisteTabelaFrete(nEmp, cFilial, cTabela, cTipTransp)` (`ganlib1.prg:81726-81786`), chamada a partir
do fechamento do pedido. A busca usa a Ordem 2 (`EMPRESA+FILIAL+TABELA+TIPTRANSP`) com fallback em
cascata, tentando, nesta ordem exata:

1. `EMPRESA + FILIAL específica + TABELA específica + TIPTRANSP`
2. `EMPRESA + "**" (todas as filiais) + TABELA específica + TIPTRANSP`
3. `EMPRESA + FILIAL específica + "**" (todas as tabelas) + TIPTRANSP`
4. `EMPRESA + "**" + "**" + TIPTRANSP` (curinga total, apenas por tipo de transporte)

Se nenhuma das quatro tentativas encontrar registro, `lExisteTabelaFrete` fica `.F.` e o valor de
frete do carrinho (`FCARPED->CFRET`, código do pedido) é zerado automaticamente — mas **apenas** se o
pedido não for do "Cardápio de Entregas" (`isPedidoME2`) nem do "novo shipping" (`isNewShipping`),
funcionalidades mais recentes que parecem ter suplantado parcialmente esse cálculo legado. Isso é
[INFERÊNCIA]: o código não documenta explicitamente por que esses dois casos são excluídos do reset.
(`ganlib1.prg:81726-81786`)

Uma segunda função, `ProcuraTabelaFrete(nEmp, cFilial, cTabela, cTipTransp, lTemLinhaBca)`
(`ganlib5.prg:11984-12047`, usada por `CalcFret_IFRS15`), repete a **mesma cascata de 4 tentativas**,
mas com um critério de aceitação mais estrito: só considera a tabela "existente" se, além do registro
ser encontrado, `LINHALB/LINLBMIN` (para linha branca) ou `LINHAOLD/LINOLDMIN` (para as demais linhas)
tiver algum valor maior que zero — ou seja, um registro cadastrado com todos os percentuais/mínimos
zerados é tratado como "não configurado" e a cascata continua para o próximo nível de fallback, ao
invés de aceitar o zero como resultado válido (diferença de comportamento em relação a
`ExisteTabelaFrete`/`VaiCobrarFrete`, que aceitam o primeiro match da cascata e só depois verificam se
os 4 campos são zero para decidir se cobra frete). **[INFERÊNCIA]**: pode ser uma duplicação/evolução
paralela da mesma regra de negócio para o novo fluxo IFRS15, mantida por segurança ao não poder alterar
a função legada usada em produção. (`ganlib5.prg:11984-12047`)

### 1.2 Fórmula de cálculo do valor de frete por item

A fórmula central está em `CalcFret()` (`ganlib2.prg:8283-8462`) e é replicada quase identicamente (com
pequenas variações de origem de dados) em `CalcFret_IFRS15()` (`ganlib5.prg:11867-11892`). Para cada
item do carrinho:

1. Determina se o produto é de "linha branca" (`MAT->MLINHA == "LB"`, eletrodomésticos de linha
   branca) ou de "outras linhas".
2. Seleciona o percentual e o valor mínimo aplicável conforme a linha:
   - Linha branca → `ETABFRETE->LINHALB` (percentual) e `ETABFRETE->LINLBMIN` (mínimo em R$)
   - Outras linhas → `ETABFRETE->LINHAOLD` (percentual) e `ETABFRETE->LINOLDMIN` (mínimo em R$)
3. Calcula o valor "cheio" do frete do item:
   - Se o percentual configurado é `> 0`: `nFreteProduto = Round((Quantidade * ValorUnitário) * (Percentual/100), 0)`
     — nota: o arredondamento aqui usa **0 casas decimais** (arredonda para inteiro) antes do passo
     seguinte.
   - Se o percentual é `0`: `nFreteProduto = Quantidade * ValorMínimo` (ou seja, quando não há
     percentual, o "mínimo" passa a ser cobrado por unidade, não uma única vez por item).
4. Aplica o piso: `nFreteProduto = Round(Max(nFreteProduto, ValorMínimo), 2)` — o frete do item nunca
   fica abaixo do valor mínimo cadastrado.
5. Acumula: `nValorFreteTotal += nFreteProduto` para todos os itens do pedido.

Fonte: `ganlib2.prg:8395-8451` (`CalcFret`) e `ganlib5.prg:11867-11892` (`CalcFret_IFRS15`, idêntica na
essência).

**Casos especiais tratados em `CalcFret`:**
- Itens marcados como "BRINDE" ou "BONIF" (bonificação) no campo `DCODTRANS` do carrinho
  (`FCARP_CP->DCODTRANS`) são **excluídos** do cálculo de frete. (`ganlib2.prg:7820,7874`)
- Itens que fazem parte de um "conjunto" (`FCARP_CP->DCONHEC` iniciando com `"CONJ"`) têm seu valor e
  quantidade agregados entre todos os componentes do conjunto antes do cálculo — o frete é calculado
  sobre o conjunto como uma unidade lógica, com valor médio de quantidade
  (`nQteTrans/nContQteTrans`). (`ganlib2.prg:7822-7893`)
- Se o pedido é de revenda (`FCARPED->CREVENDA`), o frete por item é rateado proporcionalmente ao
  valor do item sobre o total do pedido, em vez de usar o valor calculado item a item:
  `fcarp_cp->dvrfrete := nValorFreteTotal * (fcarp_cp->dunit*fcarp_cp->dqte / fcarped->cvrtot)`.
  (`ganlib2.prg:8431-8434`)
- Se `pMultRemessa` (múltiplas remessas) não foi informado explicitamente e existe item cujo código
  começa com `"99"` (convenção de "item de múltipla remessa"/kit desmembrado — [INFERÊNCIA]), o
  sistema pergunta ao operador: *"Este pedido tera somente uma remessa(Sim)^ou havera multiplas
  remessas(Nao)"*. (`ganlib2.prg:7871-7906`)

### 1.3 Determinação do tipo de transporte (FindTipTransp)

O terceiro componente da chave de busca em `ETABFRETE` é `TIPTRANSP`, resolvido por
`FindTipTransp()` (`ganlib1.prg:81790-81843`), sem parâmetros — opera sobre os alias correntes
`fcarped`/`fcarp_cp`/`scadger`:

1. Se a transportadora do pedido é a própria Fast Shop (`EhTranspFastShop(fcarped->cRetira)`), o tipo é
   `"FP"` (Frota Própria) — retorna imediatamente.
2. Caso contrário, busca em `FCARP_CP` (ordem 4, por `ctab+cped`) o campo `DTRANSP` (transportadora
   escolhida no item do carrinho):
   - Se `DTRANSP` está preenchido, consulta a tabela `ECIDENTCEP` por esse código de transportadora;
     se encontrado, o tipo é `"FTC"` (Frota Terceira Courier — atende capital/grandes centros); se não
     encontrado, o tipo é `"FTT"` (Frota Terceira Transportada — interior/território).
   - Se `DTRANSP` está vazio, busca a transportadora em `SCADGER` pelo código de retirada
     (`fCarPed->cRetira`), ordem 2; se encontrada, o tipo é `"FTT"`; se não encontrada, o tipo é
     `"FTC"`.

Ou seja, a classificação FTC vs. FTT depende de a transportadora estar cadastrada em `ECIDENTCEP`
(zoneamento de CEP por transportadora, indicando cobertura de capital) — presença = courier/capital
(FTC), ausência = interior/território (FTT). Essa regra tem lógica invertida entre os dois ramos
(`DTRANSP` preenchido vs. vazio: no primeiro ramo, achar em `ECIDENTCEP` → FTC; no segundo ramo, achar
em `SCADGER` → FTT) — vale confirmar com o time de negócio se essa assimetria é intencional ou um
possível bug de manutenção histórica. **[VALIDAÇÃO HUMANA RECOMENDADA]**

### 1.4 Quando o frete é ou não é cobrado

`VaiCobrarFrete()` (`ganlib1.prg:81846-81866`), chamada após `ExisteTabelaFrete()` ter posicionado o
registro (`nPosTabelaFrete`), retorna `.F.` (não cobra frete) somente quando os **quatro** campos
`LINHALB`, `LINLBMIN`, `LINHAOLD` e `LINOLDMIN` do registro encontrado são simultaneamente zero — ou
seja, um registro de "todas as filiais e todas as tabelas" existente mas zerado funciona como um
"frete grátis" explícito para aquele tipo de transporte.

Adicionalmente, em `VrfFrete()` (`ganlib2.prg:7743-7970`, a função "porta de entrada" chamada no
fechamento do pedido):
- Cartão BNDES (`fcarped->ccpgto == "DS"`) **nunca** cobra frete. (`ganlib2.prg:7792`)
- Frete só é calculado se `FCARPED->CFRET $ "02"` (código de frete do pedido é `"0"` ou `"2"`) **e**
  o cliente não estiver retirando na loja (`!EhRetira(fcarped->cretira)`) **e** o campo de retirada não
  estiver vazio. (`ganlib2.prg:7793`)
- Se `FCARPED->CFRET == 1` (frete cobrado pela transportadora no ato da entrega, não pela Fast Shop),
  exibe o alerta: *"O frete sera cobrado do cliente pela transportadora^no ato da entrega.^Nao havera
  entrega por intermedio da FAST SHOP"* (`ganlib2.prg:7956-7957`) — ou seja, `CFRET` é um código de 3
  valores (aparentam ser `0`/`2` = Fast Shop calcula e cobra, `1` = transportadora cobra direto do
  cliente na entrega). **[INFERÊNCIA]** quanto ao significado exato de cada dígito — não há comentário
  explícito no código listando o domínio completo de `CFRET`.
- Se, após gravar (`lGrava`), o valor de frete informado manualmente no pedido
  (`fcarped->cvrfret`) for menor que o calculado (`nValor`) e existir tabela de frete aplicável, a
  gravação é rejeitada com a tela: *"[ Valor para Frete Invalido ]"* / *"Valor informado :"* /
  *"Valor minimo    :"*, ou seja, **o operador não pode cobrar menos frete do que o mínimo calculado
  pela tabela**. (`ganlib2.prg:7926-7939`)
- Filiais com equipamento fiscal de cupom (ECF, NFC-e, MFE ou SAT) **não podem vender com cobrança de
  frete** — a venda com frete deve ser direcionada ao CD: *"A venda com cobranca de frete nao e'
  permitida em filiais com ECF/NFC-e/MFE/SAT!^Favor direcionar o pedido para o CD."*
  (`ganlib2.prg:7946-7955`) — esta é uma regra de negócio importante ligada à emissão fiscal por PDV
  local vs. centro de distribuição.

`CalculaValorFrete(lGrava)` (`ganlib1.prg:45629-45671`) é apenas um wrapper de `VrfFrete()`: primeiro
verifica se existe um registro em `TERRALIB` (pedido originado do site/e-commerce) pela chave do
pedido; se a tabela do pedido está em `{"92","71","58"}` e a condição de pagamento associada em
`TERRALIB->TCPG` não é `"9999"`, considera o frete já resolvido pelo site e não recalcula; em todos os
outros casos, delega para `VrfFrete()`. **[INFERÊNCIA]**: `"9999"` parece ser um marcador de "condição
de pagamento não determinada ainda" no fluxo web, mas isso não está documentado explicitamente.

### 1.5 Frete "contábil" segregado — CalcFret_IFRS15

Existe uma segunda gravação de frete, paralela à cobrança comercial, chamada de "Frete Contábil"
(`FCARPED->CVRFRETCTB` / `FCARP_CP->DVRFRETCTB`), calculada por `CalcFret_IFRS15()`
(`ganlib5.prg:11765-11936`). Segundo os comentários do próprio código (*"RFS36579 - Segregação e
Reconhecimento dos valores do Frete"*), essa rotina existe para atender à norma contábil **IFRS 15**
(reconhecimento de receita), segregando o valor de frete cobrado do valor de mercadoria para fins de
contabilização, **independentemente** do valor comercial de frete (`CVRFRET`) já cobrado do cliente.
Regras específicas:
- Só é calculado para pedidos de entrega (não para retirada — `EhRetira()`). (`ganlib5.prg:11808-11812`)
- **Só roda se `FCARPED->CVRFRET == 0`** (ou seja, se já existe frete comercial cobrado, o frete
  contábil não é recalculado — e se `CVRFRETCTB` já estava preenchido, é zerado por `ZeraFreteCTB()`).
  Isso sugere que o "frete contábil" é um valor de referência apenas para os casos em que a venda não
  cobra frete explicitamente do cliente mas a empresa ainda precisa reconhecer/segregar o custo de
  frete embutido no preço, por exigência contábil. (`ganlib5.prg:11814-11826`)
- Ignora itens de serviço (`myat(left(dcod,2), regua("_SERVICOS")) == 0`) no cálculo.
  (`ganlib5.prg:11841,11850`)
- Usa a mesma fórmula item-a-item de `CalcFret()` (percentual sobre valor, com piso do mínimo),
  descrita na seção 1.2, mas grava em `DVRFRETCTB`/`CVRFRETCTB` em vez de `DVRFRETE`/`CVRFRET`, e
  também replica o valor para os pedidos de origem web (`TERRAINHD`/`TERRAINCP`) quando aplicável.
  (`ganlib5.prg:11894-11931`)

---

## 2. Frete a pagar à transportadora (FRETES) — fluxo de geração do título

### 2.1 Entrada no menu e controle de acesso

O menu de frete a pagar é `TRANS1` (`gan_5d.prg:38654-38722`), acessado por senha de nível (`myhabilita`).
Apresenta 5 opções: *"MANUAL p/Transp/Carreteiros"*, *"AUTOMATICA p/carreteiros"*, *"FATURA de
carreteiros p/c.p"*, *"Entrada de fretes automatica"* e *"Entrada de faturas via TMS"* (integração com
sistema de gestão de transportes — TMS — mais recente, adicionada em 2025 conforme comentários
`DMND0001997`). O bloqueio de lançamento tardio é controlado pelo parâmetro de sistema
`Regua("_DT_LANC_FRETE")`: a partir dessa data, **apenas para a filial do CD "Cajamar I"**
(`cFilEstReg()`) ou "Cajamar III" (`cCdSpCaj3()`) as opções 3, 4 e 5 do menu ficam bloqueadas, exibindo:
*"Procedimento nao permitido no CD 63 - Cajamar I"*. (`gan_5d.prg:38657-38687`)

Este documento aprofunda a **opção "MANUAL"** (`trans1_1`, `gan_5d.prg:38724-40010`), que é a rotina
mais detalhada e revela a regra de negócio completa do fluxo; as demais opções (`trans1_2` a
`trans1_5`, região `40011-42220`) tratam variações automáticas/importação (inclusive a integração TMS
introduzida em `TRANS1_4`) e não foram lidas linha a linha por restrição de escopo/tempo — indicadas
aqui como **[NÃO APROFUNDADO — requer leitura complementar se necessário para a reescrita]**.

### 2.2 Identificação/criação da fatura de frete (trans1_1)

A tela pede o código da transportadora (`vCODT`, validado contra `SCADGER`) e o número da fatura
(`vNFAT`). Em seguida chama `EscolherFaturaFrete(NFIR, FFIR, vCODT, vNFAT, ..., @lNovo)`
(`ganlib4.prg:34985-35059`), que busca em `FRETES`/`TFRETES` (ordem por `TFEMP+TFFIL+TFCODT+TFFAT`) e:
- Se não há nenhuma fatura com esse número para essa transportadora: se a tela está em modo cadastro,
  sinaliza "fatura nova" (`lNovo := .t.`); senão, exibe *"Fatura nao encontrada!"* (ou, se a filial é o
  CD 63 Cajamar I, *"Procedimento nao permitido no CD 63 - Cajamar 1!^E permitida apenas consulta!"*).
- Se há exatamente uma fatura (mesmo número, possivelmente séries diferentes) fora do modo cadastro,
  posiciona automaticamente nela.
- Se há mais de uma (números de fatura duplicados entre séries diferentes, prática legítima porque a
  chave real inclui a série), ou está em modo cadastro, mostra uma lista de escolha (`AChoice`) com
  colunas Fatura/Série/Data Vencimento/Data Emissão, adicionando ao final a opção
  *"<< LANCAR NOVA FATURA DE FRETE >>"* quando em modo cadastro. (`ganlib4.prg:34985-35059`)

Ao criar fatura nova, o sistema valida se já existe fatura com a mesma série informada para aquela
transportadora/número (`fretes->(DbSetOrder(4), DbSeek(...))`) e, se existir, alerta: *"Ja existe uma
fatura com a serie informada!"*. Se a transportadora está integrada ao TMS
(`TransportadoraTMS(vCODT)`), a série é obrigatória apenas se o parâmetro
`hParamTMS["SERIE_PADRAO_FATURA"]` não estiver definido, e o fluxo desvia para
`TMS_ConsultaFatura()`/`TMS_ProcessaFaturaManual()` em vez de seguir manualmente. Se a transportadora
tem romaneio pendente vinculado a essa fatura (`tfretrom`), a fatura não pode ser lançada manualmente e
o sistema informa: *"Localizado Romaneio lancada na Fatura Transportador: <número>"* ou *"Documento no
processo Romaneio..."*, interrompendo o fluxo (`Loop`). (`gan_5d.prg:38923-38980`)

Ao criar (`add_rec`), grava `TFEMP`, `TFFIL`, `TFCODT`, `TFFAT`, `TFSERIE` — o restante dos campos
(vencimento, quantidade de conhecimentos, valores) é preenchido na tela seguinte. (`gan_5d.prg:38970-38980`)

### 2.3 Cabeçalho da fatura e re-totalização a partir dos conhecimentos já lançados

Independentemente de fatura nova ou existente, o sistema chama `sffillDoccobArray(...)` para montar o
array `AV` (lista de conhecimentos/CT-e já vinculados a essa fatura) e recalcular `vTQTD`
(quantidade total digitada) e `vTVLR` (valor total digitado) a partir dos registros já gravados. Os
totais oficiais da fatura (`ntfqtdc`, `ntfvlrfat`) são sempre o **maior valor entre** o que está
gravado no cabeçalho `FRETES` e o que foi recalculado a partir dos detalhes — proteção contra
dessincronização entre cabeçalho e detalhe. (`gan_5d.prg:38846-38867,38977-38997`)

Campos editáveis no cabeçalho, com suas validações:
- **Tipo de frete** (`cTipoFrete`), só editável se a fatura ainda não tiver título a pagar gerado
  (`!fretes->tftctp`), via `VerTipoFrete()`.
- **Data de vencimento**: se vazia, deve ser `> Data()` e `< Data()+31` (vencimento futuro, no máximo
  31 dias à frente); se já preenchida, só exige não-vazio e `< Data()+31`.
- **Quantidade de conhecimentos** (`ntfqtdc`): obrigatório, `> 0`.
- **Valor total da fatura** (`ntfvlrfat`): obrigatório, `> 0`.
- Se o usuário sai com ESC e os dados estão incompletos (quantidade de volumes, de conhecimentos ou
  valor da fatura zerados) e o nível de acesso permite (`_ch > 1`), a fatura recém-criada é
  **apagada** (`DeletarFaturaFrete()`) com a mensagem: *"DADOS REJEITADOS POR ESTAREM INCOMPLETOS
  !!!"*. (`gan_5d.prg:39003-39038`)

### 2.4 Lançamento dos conhecimentos de transporte (CT-e) e vínculo com a nota fiscal

Dentro do loop principal, o operador digita a chave de acesso do CT-e (`ValidaChaveCte_Tela`), que é
validada contra a base `FR_CTE`/`FR_CTE_NF`/`E_NF_NFE` via SQL, cruzando com a nota fiscal de origem
(`NF.KEYDOC_ORI`) para trazer protocolo, número do CT-e, peso, volume, valor de mercadoria
(`VRMERC`), valor a receber (`VRRECEBER`), alíquota de ICMS e razão social do destinatário.
(`gan_5d.prg:39406-39430`)

Uma regra de bloqueio de segurança fiscal (**PPM767**, "Bloqueio de entrada de CTE em local diferente
do Tomador") valida se o CNPJ do tomador do frete no CT-e corresponde à filial que está lançando a
fatura (`Valida_CNPJ_CTE`). Se divergente:
- **Divergência de CT-e** (`lBloqueioCTE`): mensagem *"CNPJ DO TOMADOR DIFERENTE DA FILIAL. NAO SERA
  POSSIVEL PROSSEGUIR."* — bloqueio absoluto, não há como prosseguir (`vCONF := 'X'`, fatura é
  excluída).
- **Divergência de destinatário de NF** (`lBloqueioNFE`): mensagem *"NOTA(S) FISCAL(IS) POSSUI(EM)
  DESTINATARIO(S) DIFERENTE(S) DO TOMADOR."* — bloqueio condicional, pode ser destravado por
  `Valida_LoginBloqueio()` (aprovação de um usuário com permissão elevada), sugerindo um segundo
  fator de aprovação/alçada para esse caso específico. (`gan_5d.prg:39113-39130,39419`)

Caso o destinatário do CT-e seja "DIVERSOS" (típico de fatura que cobre múltiplas notas/romaneio),
o sistema verifica se a transportadora tem `SCADGER->REGESP_CTE == 'S'` (regime especial de CT-e) e,
nesse caso, pede ao operador o número do romaneio e a filial, com validação de filial via `DgFilial`,
inclusive tratando exceções específicas entre os CDs de Cajamar (I e III) e São Paulo — regra
territorial que evita cruzamento indevido entre esses três CDs específicos.
(`gan_5d.prg:39435-39453`)

O operador pode excluir um conhecimento já lançado (com confirmação *"Deseja Cancelar os
lancamentos relacionado ao conhecimento <número> ?"*), o que reverte o vínculo em `FRSAID->SCONH`,
limpa `FCPED_CP->DCONHEC`, decrementa os totais acumulados da fatura (`TFQTDVOL`, `TFVLRMERC`) e
apaga o registro de `CONHEC`. (`gan_5d.prg:39334-39397`)

### 2.5 Rateio automático do frete entre notas fiscais (frateioFrete)

Atalho `[ALT+R]` na tela de lançamento aciona `frateioFrete(nEmp, cFil, cCodTransp, nNumFatura,
cSerieFat)` (`ganlib4.prg:9764` em diante), que **não pode rodar se a fatura já tem título a pagar
gerado** (`fretes->TFTCTP`), retornando a mensagem *"FATURA LIBERADA SOMENTE PARA CONSULTA"* nesse
caso. Algoritmo:

1. Para cada conhecimento (`TCONHEC`) vinculado à fatura, localiza a nota fiscal de saída original
   (em `FRSAID`, para vendas normais, ou em `ERENT`, para entradas/devoluções) e calcula a **cubagem**
   da nota via `roadshow_calc()` (função de cálculo de cubagem/volume, não aprofundada neste
   levantamento — **[NÃO APROFUNDADO]**).
2. Soma a cubagem de todas as notas da fatura (`ntotCubNotas`).
3. Para cada nota, rateia o valor total da fatura (`fretes->tfvlrfat`) proporcionalmente à sua
   cubagem: `valor_rateado_nota = (cubagem_nota / cubagem_total) * valor_total_fatura`.
4. Para eliminar o resíduo de arredondamento acumulado, a **última nota processada** (`nRecno`, o
   último registro percorrido no loop) recebe um ajuste final: seu valor de frete é substituído por
   `valor_total_fatura - soma_dos_demais_rateios_ja_aplicados`, absorvendo toda a diferença de
   centavos residual do rateio proporcional. (`ganlib4.prg:9793-9866`)

Esse é o mecanismo de distribuição do custo do frete pago à transportadora entre as diversas notas
fiscais/vendas que compuseram aquela fatura/coleta — necessário porque a fatura da transportadora é
por remessa consolidada, não por nota individual.

### 2.6 Confirmação, geração do título a pagar (TCTP) e contabilização

Ao confirmar o fechamento da fatura (`vCONF == 'S'`), a tela exibe uma checagem de consistência entre
o total informado pelo operador (`vTQTD`/`vTVLR`) e os totais do cabeçalho (`fretes->tfqtdc`/
`fretes->tfvlrfat`):
- Se **há divergência**: *"ATENCAO HA DIVERGENCIAS NO QUE FOI DIGITADO"* / *"Qtd. de
  Conhecimentos.: X   Qtd. Digitada..: Y"* / *"Valor Total da Fatura.: X   Total Digitado.: Y"* /
  *"VERIFIQUE !!!"* — o operador escolhe `[ENTER]` para continuar mesmo assim ou `[ESC]` para abortar.
- Se **os valores batem** e a fatura ainda não tem TCTP gerado: *"ATENCAO TODOS OS VALORES
  FECHARAM"* / *"DESEJA FECHAR A FATURA E GERAR CONTAS A PAGAR ?"*, com opções `[S]`onfirmar,
  `[R]`etornar ou `[A]`bortar. (`gan_5d.prg:39131-39196`)

Se abortado (`vCONF == "A"`), pede confirmação adicional (*"Se abortar sera excluido o lancamento
desta fatura. Deseja Continuar?"*) e, se sim, apaga a fatura via `DeletarFaturaFrete()`.

Se confirmado (`vCONF == "S"`):
1. Exige a data de emissão da fatura, se ainda vazia: *"Entre com a data de emissao desta
   fatura.:"* (grava em `FRETES->TFEMISS`).
2. **Gera o título a pagar** em `TCTP` (apenas na primeira efetivação, quando `!LX .and.
   !fretes->TFTCTP`):
   - Obtém um identificador de chave SAP via `pegaid("TCHAVESAP")`.
   - Grava tipo de documento fixo `TPDTIP := 'FR'` (frete), condição de pagamento fixa `TPCPGTO :=
     '00'`, parcela única (`TPARC1/TPARC2 := '01'`), banco/forma de pagamento fixo `TPBCO := 2`.
   - Chama `CONTAB_PRE(...)` para lançamento contábil prévio (débito/crédito conforme
     `ECADMOV->TDEBIT/TCREDIT`, associados ao tipo de documento "FR" cadastrado em `ECADMOV`).
   - Marca `FRETES->TFTCTP := .t.` (fatura efetivada, não pode mais ser lançada/alterada — apenas
     consultada dali em diante).
   - Chama `contabiliza("T", chave)` para gerar o arquivo/lançamento de contabilização do valor do
     frete.
   - Para cada CT-e distinto vinculado (`aDadosConhec`, deduplicado por número de documento externo),
     chama `Reg_NF_Ent_LF(.T., ...)` — registro de nota fiscal de entrada de "Livro Fiscal"
     relacionado ao frete, para fins de escrituração fiscal. **[NÃO APROFUNDADO]** quanto ao efeito
     completo de `Reg_NF_Ent_LF`.
3. Se a fatura **já** tinha TCTP gerado (reabertura para simples atualização de valor —
   `LX .and. fretes->TFTCTP .and. !vCONSUL`), apenas atualiza `TCTP->TPVAL`/`TPCDESC`/`TPUSER` e
   chama `contabiliza()` novamente, sem gerar novo título.
4. Se a transportadora está vinculada a romaneio (`at(fretes->tfcodt, _carr) > 0`), sincroniza a
   data de vencimento e o valor pago no registro de romaneio (`TFRETROM->RDTVENC`/`RVRPG`) quando
   divergentes do cabeçalho da fatura, registrando o motivo *"Alterado no modulo MANUAL p/
   <usuário>"* em um dos 5 campos de motivo disponíveis (`RMOTIV1..RMOTIV5`).
   (`gan_5d.prg:39198-39327`)

### 2.7 Vínculo estrutural FRETES ↔ CONHEC ↔ TCTP ↔ Notas Fiscais

Resumo do encadeamento de tabelas percorrido pelo fluxo acima (nomes de alias no código-fonte —
podem diferir do nome físico em Oracle, conforme observado no data-model, ex.: `FRETES`/`TFRETES`,
`CONHEC`/`TCONHEC`):

- `FRETES` (cabeçalho da fatura da transportadora) 1:N `CONHEC` (cada conhecimento de transporte/CT-e
  vinculado à fatura, chave `TFEMP+TFFIL+TFCODT+TFFAT+TFSERIE`).
- `CONHEC` 1:1 `FRSAID` (nota fiscal de venda/saída, via `TCEMP+TCFILNF+TCNF+TCSERIE`) **ou** `ERENT`
  (nota fiscal de entrada/devolução) — um conhecimento sempre se refere a uma única nota, nunca ambas.
- `FRETES` 1:1 `TCTP` (título de contas a pagar gerado, tipo `TPDTIP == 'FR'`), criado somente na
  efetivação e nunca duplicado por fatura (controlado pela flag `FRETES->TFTCTP`).
- `FRETES`/romaneio: quando a transportadora participa de coleta consolidada, `FRETES` também se
  relaciona com `TFRETROM` (romaneio de frete), sincronizando vencimento e valor.

### 2.8 Observações e pontos de atenção para a reescrita

- A trava de edição por `FRETES->TFTCTP` é o controle central de "fatura fechada" — uma vez `.T.`, a
  fatura só permite consulta e atualização pontual de valor/usuário, nunca recriação do título a
  pagar. Isso deve virar uma máquina de estados explícita no sistema novo (ex.: `ABERTA` →
  `EFETIVADA`), em vez de um único booleano combinado com múltiplas outras flags
  (`tfflagctb`, `lBloqueioLanctoFrete`, `tctp->tpbaix`) que juntas decidem se a tela abre em modo
  consulta. **[VALIDAÇÃO HUMANA RECOMENDADA]** — mapear a máquina de estados completa antes de
  reimplementar, pois a condição real de "somente consulta" é composta
  (`(lx .and. tctp->tpbaix) .or. fretes->tftctp .or. !empty(fretes->tfflagctb) .or.
  lBloqueioLanctoFrete`, `gan_5d.prg:38909`) e não está centralizada em um único campo.
- O bloqueio de lançamento tardio (`lBloqueioLanctoFrete`) é hoje restrito, por código, a duas filiais
  específicas (CD Cajamar I e Cajamar III) hardcoded via `cFilEstReg()`/`cCdSpCaj3()` — confirmar se
  isso deve ser generalizado para todos os CDs no sistema novo ou se é uma regra deliberadamente
  restrita a essas duas filiais-piloto.
- A migração de `FRETES`/`CONHEC`/`TCTP` para Oracle nativo está em andamento/parcialmente concluída
  no próprio código (branches condicionais `IsTableOracle("tfretes")`, `IsTableOracle("tconhec")`,
  `IsTableOracle("tctp")` convivem lado a lado com os caminhos DBF legados) — ao reimplementar em
  Java, usar exclusivamente os caminhos SQL/Oracle como referência de schema real, não os caminhos DBF.

---

## 3. gi_rel_os.prg — não é sobre frete; é extração de agenda de instalação de serviço (GI)

Conforme antecipado no escopo, `gi_rel_os.prg` (375 linhas, lido por inteiro) **não implementa cálculo
de frete de transporte de mercadoria**. Seu propósito de negócio real:

### 3.1 O que a tela faz

É um relatório/extração por e-mail (`Function gi_rel_os()`, linha 5) que:
1. Pede ao operador uma data inicial, data final e um e-mail de destino (concatenado automaticamente
   com `@fastshop.com.br`).
2. Chama `carregaAgendamentos(ldDataIni, ldDataFin)` para montar a tabela temporária `AGE_DET` com os
   agendamentos de instalação do período.
3. Filtra as linhas que devem aparecer no relatório via `GI_Exibe_Rel(AGE_DET->ID_SITUACA)`
   (`gi_rel_os.prg:365-373`), que verifica se o código de situação está na lista permitida pelo
   parâmetro de sistema `regua("_GI_ID_RELAT")`.
4. Gera um arquivo CSV (`ListaGIOS_<datainicial>_<datafinal>.csv`) em `/home2/servicos/`, com colunas:
   `FILIAL; NOTA; DATA VENDA DO SERVICO; SERVICO; DESCRICAO; CLIENTE; NUM OS; DATA OS; DATA AGENDA;
   COD. STATUS OS; DESCRICAO STATUS OS; FILIAL RPS; NR. RPS; SERIE RPS; DATA RPS; NR. NFSE; STATUS
   NFSE; STATUS DO SERVICO; DATA LANCAMENTO; CERTIFICADO; CHAVE SAP; CODIGO SAP SERV; CLIENTE
   PAGADOR`. (`gi_rel_os.prg:43-77`)
5. Envia o CSV por e-mail (`ger_email`) com o assunto *"Extracao do Agendamentos GI - Periodo: <data
   inicial> a <data final>"* e confirma na tela: *"E-mail enviado com sucesso."*
   (`gi_rel_os.prg:93-99`)

### 3.2 Origem dos dados: dois modos de carga (legado SQL vs. API)

`carregaAgendamentos()` (`gi_rel_os.prg:107-359`) tem **dois caminhos completos e mutuamente
exclusivos**, decididos por `GI_AGENDA_VIA_API()` — função que lê o parâmetro de sistema
`regua("_GI_API_AGENDA")` (`lib_serv.prg:13288-13297`) e retorna verdadeiro se contém `"SIM"`:

- **Via API** (`GI_AGENDA_VIA_API() == .T.`): para cada dia do intervalo, consulta o endpoint REST
  `API_PATH_AGENDA_INSTAL_RANGE` (`/v1/si/schedule/installationBaseAgenda/dates/range?firstDate=...
  &secondDate=...`) do serviço externo "SI" (Serviço de Instalação — plataforma mais nova que
  substitui as tabelas locais `GI_AGENDA`/`GI_OS`), populando `AGE_DET` a partir do JSON retornado
  (`filialId`, `nfNumber`, `clientId`, `osNumber`, `createdAt`, `scheduleDate`, `situationId`,
  `certificate`, `serviceId`). (`gi_rel_os.prg:122-193`)
- **Via SQL legado** (flag desligada): executa um `SELECT` direto contra as tabelas Oracle `GI_AGENDA`
  (agenda) e `GI_OS` (ordem de serviço), unidas por `NUM_OS`, filtrando por `DATA_CAD BETWEEN ? AND
  ?`. (`gi_rel_os.prg:195-259`)

Isso confirma, de forma direta no código-fonte, que o sistema de agendamento de instalação da Fast
Shop está em transição de tabelas locais Oracle (`GI_AGENDA`/`GI_OS`) para um microsserviço externo
dedicado ("SI"). **Para a reescrita em Java, o caminho relevante a se espelhar é provavelmente a API
"SI"**, não as tabelas legadas `GI_AGENDA`/`GI_OS` — mas isso depende do estado atual em produção.
**[VALIDAÇÃO HUMANA RECOMENDADA]**: confirmar com o time se `_GI_API_AGENDA` já está ligado em
produção e se as tabelas `GI_AGENDA`/`GI_OS` ainda recebem escrita ou já são apenas histórico.

### 3.3 Enriquecimento pós-carga

Independentemente da origem, após popular `AGE_DET`, o código enriquece cada linha
(`gi_rel_os.prg:261-350`):
- Localiza o registro de serviço em `FRSERV` (ordem 3, por certificado) ou, se não encontrado, em
  `FRSERV_TMP` (ordem 2) — sinalizando que `FRSERV_TMP` é uma tabela "temporária"/"em processamento"
  paralela a `FRSERV`, usada quando o serviço ainda não foi totalmente efetivado.
  (`gi_rel_os.prg:280-296`)
- Copia `GCLINFSERV` (cliente pagador do serviço, campo específico de obrigação fiscal municipal —
  comentário *"RFS 29806 PCR Obrigacoes Municipais"*) para `AGE_DET->CLIPAGADOR`.
- Busca a descrição do produto/serviço em `MAT->MDESC`.
- Busca o RPS/NFS-e vinculado via `FNFCONTR` (ordem 2, por `GCHAVESERV`) → `FNFSERV` (ordem 1),
  preenchendo filial/número/série/data do RPS, número da NFS-e e seu status (`"ATIVA"` se
  `FNFSERV->FNFE_CANC` vazio, senão `"CANCELADA"`), e a chave de integração SAP
  (`FNFSERV->FCHAVE_SAP`). (`gi_rel_os.prg:308-319`)
- **Normalização de status**: situações `5` ou `9` (["SEM_AGENDA_DISPONIVEL" e um código adicional
  não documentado, possivelmente específico da API — ver seção 3.4]) são remapeadas para `2`
  (Cancelado). Qualquer situação fora do intervalo `[0,7]` é remapeada para `0` (Não Agendado). Um
  comentário do próprio autor revela histórico de ajuste: a condição original comparava `ID_SITUACA==5
  .Or. ID_SITUACA==7`, e foi alterada para `ID_SITUACA==5 .Or. ID_SITUACA==9` — indício de correção de
  bug de produção (ticket `PPM1141`, 06/04/2023). (`gi_rel_os.prg:321-329`)
- Status financeiro do serviço: `"VIGENTE/PAGO"` se `GLANCCX` (flag de lançamento em caixa) verdadeiro,
  senão `"VIGENTE/NAO PAGO"`. Exceção: se `ID_SITUACA == 7` (Agenda Desmarcada), a descrição de
  situação é forçada para *"AGENDA DESMARCADA"* independentemente do texto padrão de
  `GI_RetornaDescStatus()`. (`gi_rel_os.prg:330-335`)
- Código SAP do serviço/grupo é buscado em `FRSERV_C` pela chave `GCHAVESERV + "GI"`.
  (`gi_rel_os.prg:338-342`)

### 3.4 Domínio de códigos de situação (ID_SITUACA)

Confirmado em `statusservico.ch` e usado por `GI_RetornaDescStatus()` (`lib_serv.prg:10719-10742`):

| Código | Constante | Descrição textual retornada |
|---|---|---|
| 0 | `STATUS_NAO_AGENDADO` | "SERVICO DE INSTALACAO NAO AGENDADO" |
| 1 | `STATUS_PRE_VISITA` | "SERVICO DE INSTALACAO AGENDADO - EM PRE-VISITA" |
| 2 | `STATUS_CANCELADO` | "SERVICO DE INSTALACAO DESMARCADO DA AGENDA" (ocorre quando a agenda é derrubada antes da execução) |
| 3 | `STATUS_CONCLUIDO` | "SERVICO DE INSTALACAO CONCLUIDO COM SUCESSO" |
| 4 | `STATUS_PENDENTE` | "SERVICO DE INSTALACAO PENDENTE" |
| 5 | `STATUS_SEM_AGENDA_DISPONIVEL` | (sem texto em `GI_RetornaDescStatus`; comentário do `.ch`: "tentativa de agendar indisponível no momento da gravação") — remapeado para 2 em `gi_rel_os.prg` |
| 6 | `STATUS_CANCELADO_DEV_NF` | "SERVICO DE INSTALACAO CANCELADO/ANULADO" (cancelado por devolução da NF do produto) |
| 7 | `STATUS_AGENDA_DESMARCADA` | (sem texto padrão; tratado como caso especial "AGENDA DESMARCADA" em `gi_rel_os.prg`) |
| 9 | *(não documentado em `statusservico.ch`)* | remapeado para 2 (Cancelado) em `gi_rel_os.prg` — **[INFERÊNCIA]**: possivelmente um código específico retornado apenas pela API "SI", sem equivalente nas constantes locais |

**[VALIDAÇÃO HUMANA RECOMENDADA]**: o código `9` não tem constante correspondente no `.ch` local;
confirmar com o time (ou com a documentação/contrato da API "SI") o que ele significa antes de
codificar essa regra de normalização no sistema novo.

### 3.5 Relação com o tema "frete/agendamento de entrega"

Como já registrado no `data-model/10-precos-frete-parametros.md`, a relação de `AGE_DET`/`gi_rel_os.prg`
com "frete" é apenas indireta — este relatório documenta o **agendamento de instalação de serviço**
(GI/Garantia Integral: TV, ar-condicionado etc.), não o agendamento de entrega de mercadoria nem o
cálculo de frete de transporte. O verdadeiro "agendamento de entrega" (data que o caminhão leva o
produto até o cliente) vive em outras rotinas do ecossistema `ganlib3.prg`/`ganlib4.prg`/`ganlib5.prg`
(`trata_entrega`, `grava_entrega`, `EfetivaEntrega`, `TelaSelecaoEntrega`, `calc_data_entrega` etc.,
listadas no grep de funções mas **fora do escopo explícito desta tarefa**, que restringiu a leitura a
`gi_rel_os.prg`, `gan_5d.prg` e `lib_supply.prg`). Caso a reescrita precise do fluxo completo de
agendamento de entrega de mercadoria (distinto de agendamento de instalação de serviço), recomenda-se
um levantamento dedicado dessas funções de `ganlib4.prg`/`ganlib5.prg`.
**[FORA DE ESCOPO — recomendação para levantamento futuro]**

---

## 4. lib_supply.prg — confirmação de ausência de relação com frete

`grep -n "etabfrete\|fretes->" lib_supply.prg` não retornou nenhuma ocorrência nas 642 linhas do
arquivo. O arquivo (já parcialmente lido em levantamento anterior do módulo de Estoque, sobre
planejamento de compras) não foi lido novamente aqui por não conter nenhum código relacionado a
parametrização ou cálculo de frete. Nenhuma regra de negócio de frete foi extraída deste arquivo.

---

## 5. Mensagens de erro/alerta citadas literalmente (índice de conferência rápida)

| Mensagem | Contexto | Fonte |
|---|---|---|
| "Filial invalida, somente permitido CD" | Acesso à tela de cadastro de `ETABFRETE` restrito a filiais tipo CD | `ganlib3.prg:56999` |
| "Este Tipo de Transporte ja esta Cadastrado !" | Duplicidade ao incluir registro em `ETABFRETE` (mesma chave Empresa+Filial+Tabela+TipTransp) | `ganlib3.prg:57459` |
| "[ Valor para Frete Invalido ]" / "Valor informado :" / "Valor minimo    :" | Frete informado manualmente no pedido é menor que o mínimo calculado | `ganlib2.prg:7933-7935` |
| "A venda com cobranca de frete nao e' permitida em filiais com NFC-e/MFE/SAT/ECF!^Favor direcionar o pedido para o CD." | Venda com frete em filial de PDV com emissão fiscal local | `ganlib2.prg:7950` |
| "O frete sera cobrado do cliente pela transportadora^no ato da entrega.^Nao havera entrega por intermedio da FAST SHOP" | `FCARPED->CFRET == 1` | `ganlib2.prg:7957` |
| "Ja existe uma fatura com a serie informada!" | Duplicidade ao criar nova fatura de frete (mesma transportadora+número+série) | `gan_5d.prg:38940` |
| "Localizado Romaneio lancada na Fatura Transportador: <n>" / "Documento no processo Romaneio..." | Fatura vinculada a romaneio não pode ser lançada manualmente | `gan_5d.prg:38965` |
| "FATURA LIBERADA SOMENTE PARA CONSULTA" | Fatura já efetivada (`TFTCTP`), contabilizada, ou dentro do período de bloqueio | `gan_5d.prg:38910`, `ganlib4.prg:9797` |
| "Foi identificado que esta fatura encontra-se^pendente de lancamento e nao podera ser alterada.^Sera necessario lancar novamente a fatura de frete!" | Fatura com título a pagar já baixado (`tctp->tpbaix`) sendo reaberta | `gan_5d.prg:38913` |
| "DADOS REJEITADOS POR ESTAREM INCOMPLETOS !!!" | Fatura com quantidade/valor zerados ao sair sem confirmar | `gan_5d.prg:39035,39102` |
| "CNPJ DO TOMADOR DIFERENTE DA FILIAL. NAO SERA POSSIVEL PROSSEGUIR." | CT-e com tomador divergente da filial (bloqueio absoluto) | `gan_5d.prg:39115` |
| "NOTA(S) FISCAL(IS) POSSUI(EM) DESTINATARIO(S) DIFERENTE(S) DO TOMADOR." | Divergência de destinatário (bloqueio condicional, requer login de aprovação) | `gan_5d.prg:39122` |
| "ATENCAO HA DIVERGENCIAS NO QUE FOI DIGITADO" / "Qtd. de Conhecimentos.:" / "Valor Total da Fatura.:" | Total digitado diverge do cabeçalho da fatura | `gan_5d.prg:39134-39136` |
| "ATENCAO TODOS OS VALORES FECHARAM" / "DESEJA FECHAR A FATURA E GERAR CONTAS A PAGAR ?" | Confirmação final de efetivação da fatura de frete | `gan_5d.prg:39153-39156` |
| "Se abortar sera excluido o lancamento desta fatura. Deseja Continuar?" | Confirmação de exclusão ao abortar | `gan_5d.prg:39199` |
| "Procedimento nao permitido no CD 63 - Cajamar I" / "...Cajamar 1!^E permitida apenas consulta!" | Bloqueio de lançamento tardio restrito a CDs específicos | `gan_5d.prg:38687`, `ganlib4.prg:35030` |
| "Fatura nao encontrada!" | Fatura buscada em modo consulta não existe | `ganlib4.prg:35032` |
| "Entre com a data de emissao desta fatura.:" | Data de emissão obrigatória ao efetivar | `gan_5d.prg:39215,39223` |

---

## 6. Resumo dos pontos que exigem validação humana antes de reescrever em Java

1. **Assimetria em `FindTipTransp()`** (seção 1.3): a lógica de classificação FTC/FTT usa critérios
   invertidos conforme `DTRANSP` esteja preenchido ou vazio — confirmar se é intencional.
2. **Divergência de critério entre `ExisteTabelaFrete()` e `ProcuraTabelaFrete()`** (seção 1.1): a
   primeira aceita o primeiro match da cascata mesmo com todos os valores zerados (delegando a
   decisão de "cobra ou não" para `VaiCobrarFrete()`); a segunda já embute esse critério dentro da
   própria cascata. Ambas coexistem no código atual — decidir qual comportamento é a fonte da verdade
   para o sistema novo.
3. **Significado exato do domínio de `FCARPED->CFRET`** (seção 1.4): inferido como `0`/`2` = frete
   calculado pela Fast Shop, `1` = frete cobrado pela transportadora na entrega — não há enum
   documentado no código para os demais valores possíveis.
4. **Máquina de estados real de uma fatura de frete** (seção 2.8): hoje é uma combinação de 4
   variáveis booleanas (`TFTCTP`, `TFFLAGCTB`, `TCTP->TPBAIX`, `lBloqueioLanctoFrete`) — deve ser
   modelada explicitamente.
5. **Código de situação `9` em `AGE_DET->ID_SITUACA`** (seção 3.4): sem constante correspondente no
   `.ch` local, possivelmente específico da API "SI".
6. **Estado real da migração `GI_AGENDA`/`GI_OS` → API "SI"** (seção 3.2): confirmar se a tabela local
   ainda é escrita em produção ou se já é 100% API, antes de decidir qual flute espelhar na
   reescrita.
7. **Rotinas `trans1_2` a `trans1_5` de `gan_5d.prg`** (fluxos automático, importação e integração
   TMS de fretes) não foram lidas em profundidade — necessárias apenas se a reescrita também cobrir
   esses fluxos automáticos, não só o manual.
