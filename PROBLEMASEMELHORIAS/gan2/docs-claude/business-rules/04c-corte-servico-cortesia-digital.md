# Fase 2 — Regras de Negócio: Cortesia Digital (ESERVCORT/SUPDIGCORT) e Integração Internet/E-commerce

> Domínio investigado por leitura integral de `api-order-srv.prg` (1292 linhas) e `interpartner.prg` (351 linhas), leitura
> dirigida (por `grep`) das seções de `internet.prg` (6534 linhas) e `gan_89.prg` (50025 linhas) que referenciam
> `eservcort`/`supdigcort`, e leitura do corpo completo das funções de `ganlib3.prg` (~90 mil linhas) localizadas por
> `grep -nE "^(STATIC )?FUNCTION "` filtrando por `corte|cortesia|eservcort|supdig`. O ponto de entrada real no fluxo de
> trocas (`trocas.prg`) foi encontrado por `grep -i cortesia trocas.prg` e confirmado por leitura do trecho correspondente.
> Todo achado de "função nunca chamada" foi confirmado por `grep` exaustivo na raiz do repositório (ver §6.7).

## 0. Nota de terminologia — "ESERVCORT" não é "corte de serviço"

O prefixo `CORT` em `ESERVCORT`/`ESERVCORT_CP`/`ESERVCORT_TB`/`SUPDIGCORT` significa **CORTESIA**, não "corte" no sentido de
corte/suspensão/cancelamento de serviço. Em nenhum lugar do código lido (`api-order-srv.prg`, `interpartner.prg`,
`internet.prg`, `gan_89.prg`, `ganlib3.prg`) essas tabelas representam suspensão/corte de um serviço contratado (ex.
garantia estendida cancelada por inadimplência); elas representam **campanhas de serviço gratuito ("cortesia") oferecido
ao cliente**, tipicamente o serviço "Suporte Digital" (código de serviço com prefixo `Y`, tipo de serviço `GY`),
financiado pelo fabricante do produto, vendido ao cliente por um valor simbólico de **R$ 0,01** em vez do preço de
tabela. Esta seção documenta portanto a **regra de negócio da Cortesia de Suporte Digital**, seu ciclo de vida
(concessão → rastreamento em trocas → possível cancelamento) e a integração desse mecanismo com o site/e-commerce e com
pedidos de serviço originados na internet. Já existia uma tabela real e não relacionada, `ESERVCORT` ≠ nenhuma tabela de
"corte de crédito"/bloqueio; ver `docs-claude/data-model/03-trocas-devolucoes-garantias.md` (seções `ESERVCORT`,
`ESERVCORT_CP`, `SUPDIGCORT`) para o modelo de dados já levantado, que esta análise confirma e aprofunda do lado de
regra de negócio.

---

## 1. Visão geral do mecanismo de cortesia

Uma **campanha de cortesia** (`ESERVCORT`, cabeçalho) associa um serviço de cortesia (`ECOD_CORT`, tipicamente o código
do serviço `Y`/Suporte Digital) a um conjunto de produtos elegíveis (`ESERVCORT_CP`, com saldo `ESALDO` quando a
campanha é controlada por quantidade) e a uma ou mais tabelas de preço/venda elegíveis (`ESERVCORT_TB`). A campanha tem
um `ETIPO`:
- `Q` — controlada por **Quantidade**: cada venda/concessão da cortesia debita `ESERVCORT_CP.ESALDO`; quando o saldo
  chega a zero a campanha é encerrada automaticamente (ver §3).
- `D` — controlada por **Data**: válida entre `EDATA_INI` e `EDATA_FIM`.
- `A` — variante que combina ambos os controles (evidência: `ganlib3.prg:2509,3496,3513` tratam `"A"` como um terceiro
  caso ao lado de `"Q"`/`"D"`, exigindo tanto janela de datas quanto saldo `ESALDO`). **[INFERÊNCIA]** o significado
  exato de `"A"` (provavelmente "Ambos") não está documentado em comentário explícito no código.

Quando o cliente compra um produto elegível a uma campanha ativa, o serviço de Suporte Digital é incluído no
pedido/nota **pelo valor simbólico de R$ 0,01** em vez do preço de tabela normal — esse valor de 0,01 é o marcador,
usado em todo o sistema, de "este certificado de serviço é uma cortesia" (ver `EhServCortesia()`, §2.3).
Fonte: `docs-claude/data-model/03-trocas-devolucoes-garantias.md` (seção `ESERVCORT`) + `ganlib3.prg:1836-2297`
(`Vincular_GY_Cortesia`).

---

## 2. Concessão da cortesia na venda (loja/PDV)

### 2.1 `Vincular_GY_Cortesia()` — ganlib3.prg:1836-2297

Rotina chamada durante o fechamento/edição do pedido de loja (`fcarped`/`fcarp_cp`) para vincular automaticamente o
serviço de cortesia aos produtos elegíveis do carrinho. Possui dois caminhos paralelos e funcionalmente equivalentes
(um herdado de antes da migração Oracle, mantido vivo por um `if lEServCort_cpOracle ... else ... endif`,
`ganlib3.prg:1935-2271`):

- **Caminho Oracle** (`ganlib3.prg:1935-2078`): executa uma única consulta SQL que já faz o `JOIN` de
  `eservcort_cp` → `eservcort` → `eservcort_tb` → `ecadmat`, filtrando por `p.ecod_prod = <produto do carrinho>`,
  `t.etab = <tabela de venda>`, `c.estatus = 'A'`, e a condição de elegibilidade combinada:
  `(c.etipo = 'Q' OR c.edata_fim >= hoje)` **e** `(c.etipo = 'D' OR p.esaldo > 0)` — ou seja, campanhas por data são
  checadas pela data de fim e campanhas por quantidade são checadas pelo saldo, e cada uma delas escapa da checagem que
  não lhe é aplicável (`ganlib3.prg:1938-1948`).
- **Caminho legado/DBF** (`ganlib3.prg:2079-2271`): navega manualmente `eservcort_cp` → `eservcort` → `eservcort_tb`
  fazendo a mesma checagem de elegibilidade item a item (`ganlib3.prg:2104-2119` para saldo/data, `ganlib3.prg:2141`
  para a tabela de preço).

Em ambos os caminhos, para cada produto elegível é gravado (ou reaproveitado, se já existir um registro de serviço
Suporte Digital não finalizado para aquele item/pedido) um registro em `FRSERV_TMP` com:
`gserv := "Y"`, `gvrserv := 0.01` (valor simbólico), `gvrreal := nVrServico` (valor real do serviço, para fins de
custo/ressarcimento do fabricante), `gnumcamp := <código da campanha>` — a campanha fica assim rastreada diretamente no
próprio registro de serviço. Fonte: `ganlib3.prg:2032-2058` (caminho Oracle) e `ganlib3.prg:2219-2245` (caminho legado).

### 2.2 `ServicoGYcortesia(cServico)` — ganlib3.prg:2541-2569

Função auxiliar simples: retorna `.T.` se o código de serviço informado possui **qualquer** registro em `ESERVCORT`
(sem checar status/data/saldo) — usada para responder "este código de serviço é, em tese, um tipo de serviço de
cortesia?" antes de decisões mais detalhadas. Caminho Oracle: `select SR_RECNO from eservcort where ECOD_CORT = ?`.
Caminho legado: `eservcort->(DbSetOrder(2), DbSeek(cServico))`, mas só executa a busca se
`Left(cServico,2) $ regua("_SUPORTEDIG")` — ou seja, no caminho legado a função está implicitamente restrita a serviços
de Suporte Digital; no caminho Oracle essa restrição não é aplicada (**qualquer** `ECOD_CORT` cadastrado responde
`.T.`), uma pequena divergência de comportamento entre os dois caminhos. Fonte: `ganlib3.prg:2541-2569`.

### 2.3 `EhServCortesia(cCodServ, nValor)` — ganlib3.prg:6833-6845 — função canônica de identificação

Esta é a função mais usada em todo o sistema para responder "esta instância específica de um serviço vendido é uma
cortesia?" (usada em `caixa_lib.prg`, `caixa_lib_old.prg`, `gan_89.prg` — ver §7 e §8). Regra:

```
If Left(cCodServ,2) $ regua("_SUPORTEDIG") .And. nValor <= Val(Regua("_GI_VLR_EMITE_RPS", .F.))
   lRet := .T.
EndIf
```

Ou seja: é cortesia se (a) o código do serviço começa com o prefixo configurado em `regua("_SUPORTEDIG")` (tipicamente
`GY`) **e** (b) o valor de venda do serviço é menor ou igual a um parâmetro de sistema (`_GI_VLR_EMITE_RPS`). O
comentário embutido no próprio código (`ganlib3.prg:6839`) documenta uma mudança recente:
*"DMND0001840 - Trava na emissao para NF de GYs de R$0,01 - Reinaldo - 05/03/2025 - Trocado de :
nValor==0.01 para : nValor <= Val(Regua("_GI_VLR_EMITE_RPS", .F.))"* — antes de 05/03/2025 a checagem era um teste de
igualdade exata `nValor == 0.01`; a partir dessa data passou a ser um limite parametrizável (permitindo, por exemplo,
tratar como cortesia qualquer valor até um teto configurado, não apenas exatamente R$0,01). Fonte: `ganlib3.prg:6833-6845`.

---

## 3. Encerramento automático de campanhas

Duas rotinas fecham campanhas de cortesia automaticamente, por gatilhos diferentes:

### 3.1 Por esgotamento de saldo — `SaldoGY()` (ganlib3.prg:2482-2537)

Ao devolver saldo (parâmetro `nQtd`, tipicamente negativo ao consumir 1 unidade da cortesia) para
`ESERVCORT_CP.ESALDO` de uma campanha por Quantidade (`ETIPO='Q'` ou `'A'`), se o saldo resultante for `<= 0` e a
campanha ainda não tiver `EDATA_ENC` preenchida, a rotina a encerra automaticamente:
`ESTATUS := "I"`, `EUSER_ENC := "system_1"`, `EDATA_ENC := Date()`, `EHORA_ENC := Time()`. Para campanhas apenas por
Data (`ETIPO` diferente de `"Q"`/`"A"`), o mesmo bloco de replace é usado quando `Date() >= edata_fim`. Mensagem de
alerta literal quando o par campanha+produto não é encontrado em `ESERVCORT_CP` (e a chamada não veio do TEF do site):
`'Campanha '+Str(nCampanha,6)+' e produto '+ cCodProduto +" nao encontrados em eservcort_cp.dbf - avise CPD !"`.
Fonte: `ganlib3.prg:2482-2537`.

### 3.2 Por vencimento de data — `EncerraCampanhas()` (interpartner.prg:317-350)

Rotina batch, executada como parte do `Main()` de `interpartner.prg` (job noturno que gera o arquivo de integração com
a Inter Partner, seguradora/parceiro de garantia estendida — ver cabeçalho do arquivo) **antes** de gerar o arquivo de
exportação (`Main()` chama `EncerraCampanhas()` e depois `GeraArquivo()`, `interpartner.prg:31-32`). Para toda campanha
`ESERVCORT` com `EDATA_ENC` vazia e `EDATA_FIM` preenchida, se a condição de vencimento for satisfeita, encerra a
campanha (`ESTATUS := "I"`, `EUSER_ENC := "system_2"`, `EDATA_ENC := Date()`, `EHORA_ENC := Time()`). A condição de
vencimento tem uma nuance de fuso/horário de corte do próprio job batch:

```
If Val(Left(Time(),2)) >= 23
   bCond := {|| Date() >= ESERVCORT->EDATA_FIM }   // execução antes da meia-noite
Else
   bCond := {|| Date() > ESERVCORT->EDATA_FIM }    // execução após a meia-noite
EndIf
```

Ou seja: se o job rodar às 23h ou depois (mesmo dia do vencimento), a campanha já é considerada vencida quando
`Date() == EDATA_FIM` (fechamento antecipado, no fim do dia de vencimento); se rodar depois da meia-noite (já no dia
seguinte), só fecha quando `Date() > EDATA_FIM` (ou seja, o dia `EDATA_FIM` inteiro já passou). **[INFERÊNCIA]** o
objetivo aparente é permitir que o job batch, ao rodar perto da virada do dia, feche a campanha no fim do próprio dia
de vencimento em vez de esperar o dia seguinte — mas a lógica está redigida de forma que ambas as branches, na prática,
fecham a campanha no fim do dia de vencimento ou no dia seguinte dependendo apenas do horário de execução do job, não
da hora real de vencimento da campanha; isso pode gerar até ~1 dia de diferença na data efetiva de encerramento
dependendo de quando o job batch roda. Vale confirmar com o time de negócio se esse comportamento é intencional.
Fonte: `interpartner.prg:317-350`.

---

## 4. Exportação para o site/e-commerce — `internet.prg`, função `servicos_site()`

`servicos_site(nLinha, cPathDest)` (`internet.prg:2563-3704`, função monolítica de ~1140 linhas) gera dois arquivos de
integração consumidos pelo storefront: `servicosfast*.txt` (formato legado) e `servicosfast_wcs*.txt` (formato mais
novo, "WCS"). A parte relevante para cortesia:

### 4.1 Levantamento dos produtos elegíveis à cortesia (linhas 2836-2900 e 3033-3101, blocos duplicados)

Para cada serviço cujo prefixo esteja em `regua("_suportedig")` (ex. `GY`), a rotina posiciona `ESERVCORT` na ordem 2
(`ECOD_CORT`) e itera todas as campanhas cadastradas para aquele código de serviço. Para cada campanha com
`ESTATUS == "A"` **e** cuja tabela de venda do site (`"92"`) conste em `ESERVCORT_TB`, o produto elegível é adicionado
ao vetor `aCodProSite` conforme o tipo:
- `ETIPO == "D"`: adiciona todos os produtos de `ESERVCORT_CP` da campanha, sem checar saldo (só a janela de datas é
  relevante, checada depois na escrita do arquivo — ver §4.2).
- `ETIPO == "Q"`: adiciona apenas produtos com `ESERVCORT_CP.ESALDO > 0`.
- `ETIPO == "A"`: mesma checagem de saldo que `"Q"`, mas dentro do mesmo bloco condicional de janela de datas.

Este trecho aparece **duas vezes** no arquivo (uma para quando a tabela de preço vem de `FTABPR` via SQL,
`internet.prg:2832-2900`, e outra idêntica para quando vem do caminho `ftabpr->(DbSeek(...))` legado,
`internet.prg:3033-3101`) — código duplicado, não compartilhado. Fonte: `internet.prg:2836-2900,3037-3101`.

### 4.2 Escrita do registro no arquivo de exportação (linhas 3487-3565)

Na passagem final de geração de cada linha do arquivo, se o serviço (`FSERV_SITE->codserv`) é do tipo Suporte Digital,
a rotina busca novamente `ESERVCORT` (ordem 2) pelo código do serviço:
- Se encontrar campanha **ativa** (`ESTATUS == "A"`) do tipo `"D"` ou `"A"` (`ETIPO $ "DA"`): calcula
  `cDataIni`/`cDataFin` a partir de `EDATA_INI`/`EDATA_FIM`; se `ETIPO == "A"`, também busca em `ESERVCORT_CP` (ordem 2,
  por produto) a quantidade máxima vendável — `cQtdMax := "    -1"` se `EQUANT == 0` (**-1 = venda infinita**, conforme
  comentário no código, `internet.prg:3502,3519`) ou `cQtdMax := Str(ESERVCORT_CP->ESALDO,6)` caso contrário. Se
  `ETIPO == "Q"`, mesma lógica de saldo, sem calcular datas (`cQtdMax := Space(6)` se o produto não estiver em
  `ESERVCORT_CP`). Em qualquer desses casos, `cTipoFacul := "1"` (**modalidade "1" = cortesia**, comentário
  `internet.prg:3530`) e a linha é gravada com os campos adicionais `cQtdMax + cDataIni + cDataFin + cTipoFacul`.
- Se **não** encontrar campanha de cortesia ativa para aquele serviço: grava a linha "normal" (não-cortesia), usando
  `cTipoFacul := mat->mgytipo` (o tipo de facultativo cadastrado no próprio produto/serviço) — ou seja, o site recebe
  a distinção entre "serviço facultativo pago normal" (`mgytipo`) e "serviço em cortesia" (flag fixo `"1"`) através
  desse mesmo campo de saída.

Essas informações (`cQtdMax`, `cDataIni`, `cDataFin`, `cTipoFacul`) são exatamente o que o site/e-commerce precisa para
decidir, no carrinho, se pode oferecer o Suporte Digital de graça para aquele produto, com que limite de quantidade e
até quando. Fonte: `internet.prg:3487-3565`.

---

## 5. Integração com pedidos de serviço originados no site — `api-order-srv.prg`

### 5.1 `createOrderSrv()` (api-order-srv.prg:6-213) e `cria_frserv_tmp()` (api-order-srv.prg:545-821)

`createOrderSrv()` é o ponto de entrada que recebe o JSON de um pedido do site/app contendo itens de serviço
(`hPedido["orderItems"]`) e, para cada item cujo SKU seja um serviço (prefixo em `regua("_SERVICOS")`), chama a função
estática `cria_frserv_tmp()` para gravar o registro de serviço espelhando o que a venda em loja gravaria via
`Vincular_GY_Cortesia` (§2.1) — mas aqui a origem é sempre o pedido de e-commerce (`lViaSite`/pedido do carrinho, não
uma tela de PDV).

### 5.2 Tratamento específico de cortesia GY (api-order-srv.prg:747-760)

Dentro de `cria_frserv_tmp()`, após gravar os campos padrão do serviço (`gvrserv`, `gcomisv`, etc.), há um bloco
específico apenas para o tipo de serviço `"Y"` (Suporte Digital):

```
if cTipoServ=="Y"
   If frserv_tmp->gvrserv==0.01     // BRC_CH0199734_001
      // GY com cortesia
      cOldAlias2 := alias()
      tb("eservcort")
      if eservcort->(dbsetorder(2),dbseek(frserv_tmp->gcods)) .and. eservcort->estatus=="A"
         frserv_tmp->gnumcamp := eservcort->ecod_campa
      endif
      eservcort->(dbclosearea())
      dbselectarea(cOldAlias2)
   Else
      frserv_tmp->gfil_nfsrv := IdPedFilNfse( "T", frserv_tmp->gtab, nfir, cTipoServ )  // Correcao para o APP do Vendedor/Site grave a filial de emissao da NF de Servico
   EndIf
endif
```

Ou seja: se o valor gravado para o serviço já é `0,01` (o próprio pedido do site já veio marcado como cortesia — o
valor `0,01` vem de `hPedido["orderItems"][iServ]["unitPrice"]`, calculado no lado do site/precificação, não recalculado
aqui), a rotina apenas **confirma e rastreia** a campanha (`eservcort->(dbsetorder(2),dbseek(frserv_tmp->gcods))`,
`estatus=="A"`) e grava `frserv_tmp->gnumcamp`. Se o valor **não** é `0,01` (serviço pago normal), o comportamento é
completamente diferente: calcula a filial de emissão da NF de serviço via `IdPedFilNfse()`. **Nota importante para a
reimplementação**: diferente do fluxo de loja (`Vincular_GY_Cortesia`, §2.1), este trecho **não** decrementa
`ESERVCORT_CP.ESALDO` nem grava em `SUPDIGCORT` — apenas tagueia o número da campanha no registro de serviço. **[INFERÊNCIA
— requer validação]**: não foi localizado, dentro de `api-order-srv.prg`, o ponto onde o saldo da campanha (para
campanhas do tipo `Q`) seria debitado para pedidos originados no site; ou esse débito acontece em uma rotina
compartilhada de faturamento chamada posteriormente (fora do escopo desta leitura), ou pedidos de site com cortesia
`GY` não decrementam saldo da mesma forma que vendas em loja — isso precisa ser confirmado antes de portar a regra.
Fonte: `api-order-srv.prg:596,747-760`.

### 5.3 `interpartner.prg` — cruzamento de dados de serviço por pedido (não é cortesia diretamente)

`interpartner.prg` usa `FRSERV` (não `FRSERV_TMP`) para localizar, a partir de um registro pendente de envio em
`EDADOSINP`, os dados do serviço vendido (tabela, código de serviço, certificado, filial, vendedor, série da NF) —
mas essa busca (`interpartner.prg:161-179`) filtra por `frserv->gserv $ "N_Y_X"` (Nio / Suporte Digital / assinatura
FastPrime), sem checar `gvrserv`, ou seja, **não distingue cortesia de venda paga** nesse ponto — o arquivo exportado
para a Inter Partner trata igual um Suporte Digital pago e um em cortesia. Isso é consistente com o objetivo do arquivo
(dados cadastrais do contrato de suporte, não faturamento). Fonte: `interpartner.prg:161-179`.

---

## 6. Regra central: perda da cortesia em trocas sucessivas do mesmo produto (SUPDIGCORT)

Esta é a regra de negócio de maior interesse deste domínio, já sinalizada como incerta pelo próprio autor original do
código (ver `docs-claude/data-model/03-trocas-devolucoes-garantias.md`, linhas 1036-1039). Esta seção localiza a
implementação completa, incluindo um achado crítico não documentado anteriormente: **a função que contém o comentário
de incerteza é código morto, nunca chamado em nenhum lugar do sistema**.

### 6.1 Estrutura de controle (recap)

`SUPDIGCORT` guarda, por produto/serviço/campanha, até **3 "slots" de NF**: NF1 (venda original), NF2 (entrada/remito
da 1ª troca) e NF3 (entrada/remito da 2ª troca) — confirmado pelo comentário explícito no próprio código-fonte,
`// FTROCAS->REMP + FTROCAS->RFIL + FTROCAS->RNFORI + FTROCAS->RSERIE` (`ganlib3.prg:68271`). Ver estrutura completa de
campos em `docs-claude/data-model/03-trocas-devolucoes-garantias.md` (seção `SUPDIGCORT`).

### 6.2 Ponto de entrada real no fluxo de trocas — `trocas.prg:18719-18723`

Ao finalizar uma ficha de troca/devolução/cancelamento (`ftrocas->rflag == "F" .And. ftrocas->rproc`, checado logo a
seguir em `trocas.prg:18736`), o programa principal do módulo de trocas chama, para cada tipo de serviço vinculado ao
produto devolvido, a rotina genérica de consistência de serviço. Para o Suporte Digital, especificamente:

```
*
* Faz a consistencia para Anulacao/Cancelamento do Servico GY (somente cortesia)
*
ConsistirServico("Y", ftrocas->remp, ftrocas->rfil, ftrocas->rped, ftrocas->rtab, ftrocas->rfich )
```

O comentário do próprio autor já deixa explícito que essa chamada trata **apenas cortesia** ("somente cortesia") —
serviços GY pagos normalmente não passam por esse fluxo de anulação/cancelamento. Fonte: `trocas.prg:18712-18723`
(a chamada equivalente para o serviço `"B"`/Bonsai, linha 18717, é para garantia estendida, fora deste escopo).

### 6.3 `ConsistirServico("Y", nEmpresa, cFilial, nNumPedido, cTabela, nFicha)` — ganlib3.prg:36425-37600+

Procedure (não Function — não retorna valor) de ~1200 linhas. Fluxo geral:

1. Reconstrói a lista de itens efetivamente devolvidos/cancelados no pedido original (`aDevolvidos`), cruzando
   `FRSAID` (a nota de venda original do pedido) com `FRSCOMP` (quando a NF foi cancelada/tem NF de entrada vinculada)
   ou `FRSDV` (quando houve devolução parcial) — mesma lógica de saldo já documentada em
   `docs-claude/data-model/03-trocas-devolucoes-garantias.md` (seção `FRSDV`, função `verif_s2()`), agora aplicada do
   lado do serviço. Fonte: `ganlib3.prg:36564-36681`.
2. Para cada produto do pedido elegível ao tipo de serviço (`Produto_Elegivel_Servico(cCodProduto, "G"+cTipoServ)`,
   aqui `"GY"`), verifica se a quantidade devolvida cobre a quantidade vendida daquele item
   (`aDevolvidos[nPosDev,2] >= hRegtp:dqte` → `lItemOK := .t.`). Fonte: `ganlib3.prg:36736-36763`.
3. Para cada certificado de serviço (`FRSERV`/`FRSERV_TMP`) vinculado àquele produto+pedido+tabela, com
   `gserv == cTipoServ` (`"Y"`) e status ainda não finalizado (`gstatus` vazio), decide **manter ativo** ou
   **cancelar** o certificado — este é o núcleo da regra, detalhado em §6.4. Fonte: `ganlib3.prg:36815-37010`
   (o bloco aparece duplicado: uma vez para o caminho Oracle de `FRSERV`/`FRSERV_TMP`, `ganlib3.prg:36802-36945`, e
   uma vez para o caminho DBF legado, `ganlib3.prg:36946-37010` — logicamente idênticos).

### 6.4 Decisão por certificado — manter cortesia ativa vs. cancelar (ganlib3.prg:36815-36933)

```
nNroCamp := 0
If frserv->gserv="Y" .and. frserv->gvrserv = 0.01 .and. empty(frserv->gstatus) .and. ftrocas->rtip $ "DT"
   nNroCamp := TemSupDigCort( frserv->gemp, frserv->gfil, frserv->gnf, frserv->gserie, frserv->gcodp, frserv->gcli, frserv->gdtvengar, frserv->gtab )
EndIf
If frserv->gserv="Y" .and. frserv->gvrserv = 0.01 .and. empty(frserv->gstatus) .and. ftrocas->rtip $ "DT" .and. nNroCamp <> 0
   ' -- grava/atualiza rastreamento em SUPDIGCORT via GrvSupDigCort() (duas chamadas, ver §6.6) --
   ' -- o certificado permanece ATIVO (gstatus não é alterado) --
elseif lItemOK
   ' -- CANCELA o certificado: gstatus:="C", gdttcanc:=Date(), gdtcanccx:=Date() --
   ' -- se gserv="B" trata como Bonsai; senão chama GravaGY(...,"C" ou "D",...) e contabiliza o cancelamento --
endif
```

Ou seja: o certificado de cortesia **só permanece ativo** quando `TemSupDigCort()` retorna um código de campanha
diferente de zero (§6.5). Em **qualquer outro caso** em que o item foi efetivamente devolvido (`lItemOK`), o
certificado é **cancelado** (`gstatus := "C"`) e a baixa é contabilizada (`Contabiliza(ContabTipoServ(...))`,
`ganlib3.prg:36925-36928`). Isso significa que a decisão de "perder ou não a cortesia" acontece **a cada troca**, não
apenas na segunda — condicionada inteiramente ao resultado de `TemSupDigCort()`. Fonte: `ganlib3.prg:36815-36933`
(caminho Oracle) e `ganlib3.prg:36953-37010` (caminho legado, idêntico).

### 6.5 `TemSupDigCort()` — verificação de elegibilidade/antiduplicidade (ganlib3.prg:68178-68266)

Checagem em 3 níveis, na ordem:

1. **`SUPDIGCORT` ordem 3** (`CODEMP1+CODFIL1+NUMNF1+SERINF1`), buscando pela NF do certificado sendo processado —
   comentário do código: *"verifica se eh 2a devolucao do mesmo produto com Sup Dig Cortesia"*. Se encontrar, retorna
   `supdigcort->codcampa` do registro já existente.
2. **`SUPDIGCORT` ordem 1** (mesma composição de chave) — comentário: *"verifica se eh 2a devolucao de uma NF ja
   devolvida"*. Se encontrar, mesmo retorno.
3. Se nenhuma das duas encontrar: checagem "a frio" de elegibilidade — exige um registro em `FRSERV` para o serviço
   `"Y"` casando empresa/filial/NF/cliente com `gvrserv = 0.01` e `gstatus` vazio, **e** um registro em `FRSCOMP`
   correspondente (empresa/filial/NF/série/produto). Satisfeitas as duas condições, consulta `ESERVCORT_CP`/`ESERVCORT`
   (caminho Oracle: `SELECT ... FROM eservcort_cp LEFT JOIN eservcort ON ... AND eservcort.etipo in ('D','Q') AND
   eservcort.EDATA_ENC IS NOT NULL LEFT JOIN eservcort_tb ...`, filtrando por produto e checando a data do documento
   contra `EDATA_APRO`/`EDATA_ENC`; caminho legado: laço manual em `ESERVCORT_CP` checando `ESERVCORT_TB` pela tabela e
   depois `ETIPO` Q/D contra as mesmas datas). Se achar uma campanha com janela `[EDATA_APRO, EDATA_ENC]` cobrindo a
   data do documento, retorna essa `ECOD_CAMPA`.

**Achado que exige validação humana**: o próprio documento de modelo de dados já observa
(`docs-claude/data-model/03-trocas-devolucoes-garantias.md:987-988`) que a ordem 3 de `SUPDIGCORT` tem "a mesma
composição do order 1", citando isso como "possivelmente índice alternativo/duplicado ou variante de filtro". Se as
ordens 1 e 3 forem, de fato, o mesmo índice físico (mesma chave, mesmo resultado de busca), então os passos 1 e 2 acima
de `TemSupDigCort()` são **redundantes** — sempre retornam exatamente o mesmo resultado, e a distinção pretendida pelo
comentário do código ("2ª devolução do mesmo produto" vs. "2ª devolução de uma NF já devolvida") **não existe de fato
no comportamento atual**. Isso deveria ser confirmado diretamente na DDL Oracle de `SUPDIGCORT` (definição real dos
índices 1 e 3) antes de portar esta lógica para Java, pois muda materialmente se "1ª troca" e "2ª troca" são
distinguíveis por essa função. Fonte: `ganlib3.prg:68178-68266`.

### 6.6 `GrvSupDigCort()` — gravação do rastreamento (ganlib3.prg:68309-68442)

Chamada duas vezes em sequência a partir de `ConsistirServico` quando `nNroCamp <> 0` (§6.4):

- **1ª chamada** — `GrvSupDigCort(frserv->GCODS, frserv->GCERT, frserv->GCODP, nNroCamp, frserv->gemp, frserv->gfil,
  frserv->gtab, frserv->gnf, frserv->gserie, frserv->gcli)`: como `pcodserv`/`pcodprod`/`pcodcamp` estão preenchidos,
  cria (se não existir) ou atualiza o **slot 1 (NF1 = venda original)** de `SUPDIGCORT` com `codserv`, `codcert`,
  `codprod`, `codcampa`. Antes de gravar, `ConsistirServico` já checou via uma query auxiliar
  (`select * from supdigcort where codcert=? and NUMNF1=? and serinf1=? and codfil1=? and codemp1=? and codprod=? and
  codcert=?`, `ganlib3.prg:36829-36835`) se aquele certificado específico já está gravado, para não duplicar.
- **2ª chamada** — `GrvSupDigCort(nil, nil, frserv->GCODP, nil, frserv->gemp, frserv->gfil, frserv->gtab, frserv->gnf,
  frserv->gserie, frserv->gcli, ftrocas->remp, ftrocas->rfil, ftrocas->rtab, erent->tdocext, erent->tserie,
  frsaid->scli, nil,nil,nil,nil,nil,nil)`: como `pcodserv` vem `nil`, a função entra no ramo que grava o **slot 2
  (NF2 = NF de entrada/remito desta troca)** — preenche `codEmp2/codFil2/codTab2/numNF2/seriNF2/codcli2` com os dados
  do remito de entrada (`ERENT->TDOCEXT`/`TSERIE`) gerado por **esta** troca, casando pelo produto (`codprod =
  pcodprod`) e só se `numNF2` ainda estiver vazio (`Empty(supdigcort->numNF2)`).

**Nenhuma chamada dentro de `ConsistirServico`/`TemSupDigCort`/`GrvSupDigCort` grava o slot 3 (NF3)** — o único código
que grava `numNF3`/`codEmp3`/etc. é `TranSupDigCort()` (§6.7), que é código morto. Fonte: `ganlib3.prg:68309-68442`,
chamadas em `ganlib3.prg:36837-36851,36968-36982`.

### 6.7 A regra "perde a cortesia na 2ª troca" está em código morto — achado crítico

O comentário citado no documento de modelo de dados está dentro de `TranSupDigCort()`:

```
Function TranSupDigCort(pcodprod,pcodEmp2,pcodFil2,pcodTab2,pnumNF2,pseriNF2,pcodcli2,pcodEmp3,pcodFil3,pcodTab3,pnumNF3,pseriNF3,pcodcli3 )
...
If supdigcort->codprod == pcodprod .and. Empty( supdigcort->numNF3 ) // tem q ser 1 unica vez mesmo ?????? se trocar o prod 2 vezes perde a cortesia na 2a x
   ' -- transfere o vínculo do serviço GY para a nova NF de refaturamento (NF3) e chama GrvSupDigCort para gravar o slot 3 --
Endif
```

(comentário idêntico, ipsis litteris, nas duas ocorrências: `ganlib3.prg:68496` e `ganlib3.prg:68515`). A condição
`Empty(supdigcort->numNF3)` é exatamente o mecanismo de "só uma vez": se o slot 3 já estiver preenchido (ou seja, o
produto já passou por uma transferência anterior), a transferência da cortesia para a nova nota é **silenciosamente
ignorada** (o `If` simplesmente não executa, sem gerar nenhum log/alerta) — daí a leitura de que "trocar o produto 2
vezes perde a cortesia na 2ª vez".

**Porém**: foi feita uma busca exaustiva por chamadas a `TranSupDigCort(` em toda a raiz do repositório
(`grep -rn "TranSupDigCort\s*(" --include=*.prg .` e variantes case-insensitive), cobrindo `trocas.prg`,
`caixa_lib.prg`, `caixa_lib_old.prg`, `api-order-srv.prg`, `internet.prg`, `interpartner.prg`, `gan_*.prg`,
`ganlib1.prg`, `ganlib2.prg`, `ganlib4.prg`, `ganlib5.prg`, `ganlib6.prg` e as 4 variantes de `ganlib3*.prg`
(`ganlib3.prg`, `ganlib3_new.prg`, `ganlib3_old.prg`, `ganlib3_old_090926.prg`). **O único resultado em cada arquivo é a
própria declaração da função** (`Function TranSupDigCort(...)`) — nenhuma chamada real foi encontrada em lugar
nenhum do código-fonte disponível. A mesma busca foi repetida para as duas outras funções da família que também nunca
apareceram como chamadas em nenhum outro arquivo: `TemTranSupDig()` (`ganlib3.prg:68269-68281`) e
`Possui_Cortesia_Sup_Digital()` (`ganlib3.prg:68579-68622`) — ambas igualmente **nunca chamadas**.

**Conclusão**: das cinco funções da família "SUPDIGCORT" (`TemSupDigCort`, `GrvSupDigCort`, `TemTranSupDig`,
`TranSupDigCort`, `Possui_Cortesia_Sup_Digital`), apenas as duas primeiras (`TemSupDigCort` e `GrvSupDigCort`) são
efetivamente alcançáveis em produção, a partir de `trocas.prg:18723` → `ConsistirServico()`. A regra literal de "perde
a cortesia após a 2ª troca", com o mecanismo específico de slot 3 e o comentário de dúvida do autor original, está
**em código morto e não é executada no sistema em produção hoje** (partindo do pressuposto — ver observação abaixo —
de que `ganlib3.prg` é o arquivo efetivamente compilado/ativo, e `ganlib3_new.prg`/`ganlib3_old.prg`/
`ganlib3_old_090926.prg` são variantes históricas/arquivadas, conforme sugerem os próprios nomes de arquivo; isso não
foi confirmado contra a configuração de build/RDD do projeto). Fonte: `ganlib3.prg:68444-68536` (função completa) +
busca por chamadas (comando acima, zero resultados fora da própria declaração).

### 6.8 O que efetivamente acontece hoje quando o mesmo produto é trocado mais de uma vez **[INFERÊNCIA — parcialmente traçado]**

Com base apenas no caminho de código alcançável (§6.3-§6.6):

- **1ª troca**: no fechamento da ficha, `ConsistirServico("Y",...)` roda para o certificado GY vinculado ao produto
  devolvido. Se `TemSupDigCort()` encontrar uma campanha ainda elegível (seja porque já existe um registro em
  `SUPDIGCORT` para aquela NF — nível 1/2, com a ressalva de possível redundância de índice do §6.5 — seja porque a
  checagem "a frio" de nível 3 encontra uma campanha `ESERVCORT`/`ESERVCORT_CP` ainda ativa/dentro da janela), o
  certificado **permanece ativo** e `SUPDIGCORT` é atualizado com o slot 1 (NF de venda original) e o slot 2 (NF de
  entrada desta troca). Se a campanha do fabricante já tiver sido encerrada/esgotada nesse meio-tempo (§3), o
  certificado é **cancelado já na 1ª troca** — a perda da cortesia, neste código, não está amarrada ao número da
  troca, mas à vigência da campanha do fabricante no momento em que cada troca é processada.
- **2ª troca do produto de reposição** (o item recebido na 1ª troca, agora sob uma NF de venda nova): ao ser devolvido
  por sua vez, `ConsistirServico` roda novamente, agora com o `FRSERV` vinculado a essa **nova** NF. `TemSupDigCort()`
  é chamado com essa nova NF como chave — como `GrvSupDigCort` (§6.6) só grava `SUPDIGCORT` com a chave da NF de venda
  **original** (slot 1) e da NF de **entrada/remito** de cada troca (slots 2/3, este último nunca alcançado), os
  níveis 1/2 de `TemSupDigCort()` tendem a **não encontrar** um registro para essa NF de venda intermediária, caindo
  para o nível 3 (checagem "a frio"): se a campanha do fabricante ainda estiver ativa/com saldo, a cortesia **pode
  continuar sendo preservada indefinidamente em trocas sucessivas**, contradizendo a leitura de "perde na 2ª troca".

Este último ponto **não foi confirmado com certeza absoluta** nesta leitura: não foi rastreado, dentro do escopo desta
tarefa, exatamly qual rotina de `trocas.prg` cria o novo registro `FRSERV`/`FRSERV_TMP` para o produto de reposição
recebido na troca (isto é, se esse novo registro herda ou não algum vínculo com o certificado original de forma que
mudaria essa análise). Recomenda-se uma investigação dedicada e focada em `trocas.prg` antes de assumir esta conclusão
como definitiva.

### 6.9 Recomendações explícitas antes de reimplementar em Java

1. **Decidir com o time de negócio** se "a cortesia deve ser perdida após a 2ª troca do mesmo produto" é a regra
   pretendida (a leitura mais natural do comentário do autor original) ou se o comportamento de fato observável hoje em
   produção (cortesia sobrevive enquanto a campanha do fabricante estiver ativa, independente do número de trocas —
   §6.8) é o que deve ser preservado no sistema novo. **Não presumir que o comentário no código morto reflete o
   comportamento real do sistema.**
2. **Confirmar na DDL Oracle** se os índices 1 e 3 de `SUPDIGCORT` são realmente distintos (§6.5) — isso determina se
   "1ª troca já registrada" e "2ª troca já registrada" são hoje sequer distinguíveis pela lógica existente.
3. **Não portar `TranSupDigCort()`/`TemTranSupDig()`/`Possui_Cortesia_Sup_Digital()` como se fossem regras ativas** —
   são código morto confirmado; se a regra de "perde na 2ª troca" for validada como intencional pelo negócio, ela
   precisará ser **reprojetada** (possivelmente reaproveitando a estrutura de dados de 3 slots como inspiração, mas
   não a implementação literal, que nunca rodou em produção).
4. Rastrear, em uma investigação futura e dedicada, a criação do registro `FRSERV`/`FRSERV_TMP` do produto de
   reposição dentro de `trocas.prg`, para fechar com certeza a análise de §6.8.

---

## 7. Bloqueio de emissão de NF/RPS e lançamento de caixa para cortesia R$0,01 — `caixa_lib.prg`

Desde 05/03/2025 (demanda `DMND0001840`, "Trava na emissao para NF de GYs de R$0,01"), `EhServCortesia()` (§2.3) é usada
extensivamente em `caixa_lib.prg`/`caixa_lib_old.prg` para **pular** o processamento normal de emissão de NF/RPS e
lançamento de caixa quando o serviço é uma cortesia GY de R$0,01:

- `caixa_lib.prg:15048,15084`: pula a checagem de lançamento anterior no caixa (`tloj_l`) para o tipo de serviço
  quando `!EhServCortesia(...)`, ou seja, **inverte** a lógica normal quando é cortesia.
- `caixa_lib.prg:15148-15161`: força a linha a ser tratada como "já lançada"
  (`.or. (EhServCortesia(frserv->gcods, frserv->gvrserv))`) e, dentro do bloco de gravação, grava `gchavecx` de forma
  diferente para cortesia com `gnf==999999` (serviço avulso, sem NF vinculada) — comentário
  `"PPM341_002 - Oferecer GY Cortesia - Reinaldo - 08/10/2020"`.
- `caixa_lib.prg:42247-42249`: guarda de saída antecipada — `If EhServCortesia(frserv->gcods, frserv->gvrserv) ...
  Return NIL EndIf` — pula por completo uma rotina de contabilização/lançamento para linhas de cortesia.
- `caixa_lib.prg:12867-12879`: ao transferir serviços pendentes de `FRSERV_TMP` para a nova nota fiscal, se o serviço é
  cortesia (`EhServCortesia`) **e** já existe uma cortesia equivalente disponível para transferência
  (`aProdutos_Servicos_a_Transferir`), o registro de `FRSERV_TMP` **não é importado** para a nova nota — comentário do
  código: *"Se for cortesia e para o mesmo produto existir um suporte cortesia disponibilizado para tranferencia nao
  transfere do frserv_tmp"*.

Estas regras são relevantes para a reimplementação porque determinam **quando o sistema não deve gerar NF/RPS** para a
linha de serviço em cortesia — comportamento que precisa ser replicado explicitamente, não como efeito colateral de
outra regra. Fonte: `caixa_lib.prg:15048,15084,15148-15161,15264-15265,25657,25676,25769,25792,42247-42249,12860-12879`
(mesmas linhas replicadas em `caixa_lib_old.prg`, ver grep no início da investigação).

---

## 8. Relatório de faturamento — `gan_89.prg:22238-22246` (apenas leitura, não é regra de negócio)

Em uma rotina de relatório de faturamento (impressão `@ln,3 say ...`), quando a linha de serviço é GY e
`abs(gvrserv)==0.01`, o relatório **reabre `ESERVCORT`** e usa `eservcort->evalor` (o valor "cheio"/comercial do
serviço, definido no cadastro da campanha) como valor a exibir no relatório em vez do valor simbólico de R$0,01
realmente lançado — para que o relatório mostre o valor "real" do serviço concedido em cortesia, não o preço de venda
zerado. Isso é **puramente de apresentação**: não há `Rec_Lock`/`Replace` neste trecho, portanto não altera dado
persistido nem participa da regra de perda/manutenção da cortesia. Fonte: `gan_89.prg:22238-22246`.

---

## 9. Mensagens/alertas literais coletadas

| Mensagem | Contexto | Fonte |
|---|---|---|
| `'Campanha '+Str(nCampanha,6)+' e produto '+ cCodProduto +" nao encontrados em eservcort_cp.dbf - avise CPD !"` | `SaldoGY()`, ao devolver saldo de campanha sem achar o par campanha+produto (e a chamada não é via TEF do site) | `ganlib3.prg:2531` |
| `'Servico nao cadastrado '+cCodServico` | `Vincular_GY_Cortesia()`, quando o serviço de cortesia identificado não é encontrado em `mat` (cadastro de produto/serviço) | `ganlib3.prg:2014,2201` |
| `"AGENDAMENTO PARA INSTALACAO REALIZADO COM SUCESSO."` / mensagens de e-mail de agendamento | `agendarServicos()` — não é cortesia GY, mas serviço de instalação (`GI`/`GIKM`) vendido via API do site; incluído por estar no mesmo arquivo `api-order-srv.prg` | `api-order-srv.prg:1054-1113` |
| `"service "+AllTrim(cSKU)+": missing or invalid parentSku"` / `"produto "+cProdVinc+" nao elegivel ao servico "+Left(cSKU,2)` | `validateOrderSrv()`, validações de pedido de serviço do site (não específicas de cortesia, mas parte da integração e-commerce) | `api-order-srv.prg:300,322,336,342` |

---

## 10. Mapa de chamadas confirmado (para rastreabilidade)

```
trocas.prg:18723
  └─ ConsistirServico("Y", ftrocas->remp, ftrocas->rfil, ftrocas->rped, ftrocas->rtab, ftrocas->rfich)   [ganlib3.prg:36425]
       ├─ TemSupDigCort(...)                                                                              [ganlib3.prg:68178]  — ALCANÇÁVEL
       └─ GrvSupDigCort(...)  (2 chamadas por certificado elegível)                                       [ganlib3.prg:68309]  — ALCANÇÁVEL

ganlib3.prg:759  (contexto de garantia/Bonsai, fora do escopo desta doc)
  └─ ConsistirServico("B", fcarped->cemp, fcarped->cfil, fcarped->cped, fcarped->ctab)

ganlib1.prg:46291,46296,46943,46948,48564,48569,50005,50010,50373,50378  (dentro de ver_ped(), dentro de rotina de pedido antecipado cancelado)
  └─ MostraCheckListGB(...)   [ganlib3.prg:35840]  — rotina distinta de ConsistirServico, não referencia SUPDIGCORT diretamente

Function TemTranSupDig(...)              [ganlib3.prg:68269]  — NUNCA CHAMADA (confirmado por grep)
Function TranSupDigCort(...)             [ganlib3.prg:68470]  — NUNCA CHAMADA (confirmado por grep) — contém o comentário de incerteza sobre "perde a cortesia na 2ª troca"
Function Possui_Cortesia_Sup_Digital(...)[ganlib3.prg:68579]  — NUNCA CHAMADA (confirmado por grep)

api-order-srv.prg:747-760  (dentro de cria_frserv_tmp(), chamada por createOrderSrv())
  └─ eservcort->(dbsetorder(2),dbseek(frserv_tmp->gcods))   — apenas tageia gnumcamp, não grava SUPDIGCORT nem decrementa saldo

internet.prg:2563-3704  servicos_site()
  └─ consulta ESERVCORT/ESERVCORT_CP/ESERVCORT_TB para montar arquivo de export ao site (servicosfast.txt / servicosfast_wcs.txt)

interpartner.prg:25-35  Main()
  └─ EncerraCampanhas()   [interpartner.prg:317]  — fecha campanhas ESERVCORT vencidas por data, job batch diário
```

---

## 11. Pontos que exigem validação humana antes de qualquer reimplementação (resumo)

1. **[CRÍTICO]** A regra "perde a cortesia após a 2ª troca do mesmo produto" está implementada apenas em código morto
   (`TranSupDigCort()`, nunca chamado — §6.7). O comportamento real hoje em produção (via `ConsistirServico()` →
   `TemSupDigCort()`/`GrvSupDigCort()`) não implementa essa contagem de "2ª vez" da mesma forma — a cortesia pode ser
   perdida já na 1ª troca (se a campanha do fabricante tiver vencido) ou preservada em trocas sucessivas (se a
   campanha ainda estiver ativa). **É necessário decidir com o negócio qual das duas é a regra pretendida.**
2. Confirmar se os índices (orders) 1 e 3 de `SUPDIGCORT` são realmente distintos na DDL Oracle de produção — isso
   determina se a lógica de `TemSupDigCort()` sequer distingue "1ª" de "2ª" devolução hoje (§6.5).
3. Confirmar se pedidos de serviço GY-cortesia originados no site (`api-order-srv.prg`) decrementam o saldo de
   `ESERVCORT_CP` em algum outro ponto do sistema não coberto nesta leitura (§5.2) — sem isso, campanhas do tipo `Q`
   vendidas via site poderiam nunca esgotar o saldo corretamente.
4. Confirmar se `ganlib3.prg` é de fato o arquivo ativo em produção (vs. `ganlib3_new.prg`/`ganlib3_old.prg`/
   `ganlib3_old_090926.prg`, que parecem ser cópias históricas com a mesma lógica) — presumido pelo padrão de nomes,
   não confirmado contra configuração de build.
5. A janela de horário de corte em `EncerraCampanhas()` (§3.2, `interpartner.prg:321-327`) pode gerar até ~1 dia de
   diferença na data de encerramento efetivo de uma campanha dependendo do horário em que o job batch roda —
   confirmar se isso é intencional.
