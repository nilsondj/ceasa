# Regras de Negócio: Custo Médio, Reserva de Estoque e Inventário Físico

> Reconstruído por engenharia reversa do código-fonte xHarbour/Harbour do sistema GAN
> (`PROBLEMASEMELHORIAS/gan2`, raiz `.prg`), sem acesso a DDL. Escopo: **custo médio móvel**,
> **reserva de estoque** (reserva técnica / `ESTOQRES`) e **inventário físico**.
>
> Arquivos lidos na íntegra: `calc_ultvm.prg`, `cor_media.prg`, `cor_media2016.prg`,
> `rot_medmovel.prg`, `api-reservation.prg`, `inventerc.prg`, `rev_aa.prg`. Complementarmente,
> por serem indispensáveis para responder as perguntas de negócio pedidas (duração/expiração de
> reserva), também foram lidos `res_tecn.prg` e `restec.prg` (não estavam na lista original, mas
> são os únicos pontos do código que implementam a expiração automática de reserva — sem eles a
> pergunta "quanto tempo dura a reserva" ficaria sem resposta). Para `ganlib1-6.prg`
> (60-90 mil linhas cada) foi feito `grep` de `FUNCTION`/`STATIC FUNCTION` por
> `custo|medio|reserv|invent|egrpmat`, seguido de leitura pontual do corpo das funções
> candidatas e de outras localizadas via grep textual (`ApagaReservaTecnica`, `LibReserva`,
> `QtdDisponivel`/`QtdDisp`, `QtdBloqDanif`, `PegaDiasPack`, `SelEstoq`).
>
> Toda regra cita a fonte (`arquivo.prg:linha` ou nome da função). Dedução sem confirmação
> explícita no código está marcada **[INFERÊNCIA]**. Mensagens de erro/alerta foram citadas
> literalmente sempre que possível.

## Achados que exigem atenção antes de qualquer reimplementação

1. **As duas rotinas "oficiais" de correção de custo médio estão desabilitadas em produção**
   (`cor_media.prg`, `cor_media2016.prg`) — confirmando o achado independente já registrado pela
   análise do módulo fiscal. A única ferramenta de ajuste de custo médio **ativa** hoje é
   `rot_medmovel.prg` (menu "Ajuste Média Móvel"), que funciona por **importação de arquivo CSV**
   com valores fornecidos externamente (contabilidade), não por um algoritmo de recálculo
   automático dentro do próprio GAN.
2. **Não foi localizada, dentro do escopo lido, a rotina que recalcula `EMED_ATU` automaticamente
   a cada entrada de nota fiscal** (o "motor" de custo médio em tempo real). O que existe são
   apenas rotinas de **correção/ajuste manual ou em lote** que reescrevem `EMED_ATU`/`EVR_ATU`
   depois do fato. Ver seção [Lacuna de investigação](#lacuna-de-investigação-cálculo-automático-em-tempo-de-entrada).
3. **`calc_ultvm.prg` não calcula custo médio.** Apesar do nome sugerir "último valor médio",
   o conteúdo real do arquivo atualiza apenas a **data da última venda** (`EDT_VM`/`EDT_VMTAB`)
   em `ESTOQ`, a partir da tabela `VMBASE` (base de vendas). Ver seção dedicada abaixo.
4. **Reserva de estoque tem uma regra pouco óbvia de "venda sem estoque físico"**: se o produto
   tem `EDIASPACK.DDIASPACK > 0` (dias de pack configurados) para a filial, o pedido é aceito
   mesmo sem estoque disponível suficiente, mas **nenhuma reserva é de fato gravada em
   `ESTOQRES`** nem o campo `BLOQ1` é incrementado — o retorno da API ainda é de sucesso. Ver
   [Reserva de Estoque § regra de "dias de pack"](#regra-de-exceção----dias-de-pack-venda-sem-lock-físico).
5. **`inventerc.prg` não é inventário físico geral** — é uma rotina específica para **inventário
   de mercadoria de terceiros (consignação, tabela `ETERC`) em filiais fechadas/desativadas**,
   que converte o saldo de terceiros em perda (`B03`). A tabela `EINV` (a que de fato representa
   contagem física de inventário, conforme já documentado em
   `docs-claude/data-model/04-estoque-movimentacao-wms.md`) é manipulada em `gan_wms.prg` e
   `gan_1.prg`, ambos fora do escopo desta leitura (arquivos grandes, não couberam no pedido
   original). Ver seção [Inventário Físico](#inventário-físico).
6. **`rev_aa.prg` é uma rotina de consistência/reconstrução de estoque**, não uma "revisão AA" de
   negócio identificável por nome — o significado da sigla "aa" não pôde ser determinado a partir
   do conteúdo do arquivo nem de comentários. Marcado **[INFERÊNCIA]**.

---

## Custo Médio Móvel

### `cor_media.prg` e `cor_media2016.prg` — confirmado: rotinas desabilitadas

Ambos os arquivos são telas de correção manual de custo médio (`EMOVIMTO->MVAL`, `FRSCOMP->RSMEDMOVEL`,
`ERECOMP->REMEDMOVEL`) que **abortam imediatamente na primeira linha executável**, antes de
qualquer lógica de negócio:

```
LOGTxt("cor_media.prg" + sen_nome, "rotina desabilitada")
MyAlert("ROTINA DESABILITADA")
QUIT
```
(`cor_media.prg:25-27`)

```
LOGTxt("cor_media2016.prg" + alltrim(upper(getenv("LOGNAME"))), "rotina desabilitada")
MyAlert("ROTINA DESABILITADA")
QUIT
```
(`cor_media2016.prg:21-23`)

Todo o código abaixo dessas linhas (telas, `AjustaMedia()`, `retSaldoEstoque()`, `AtualizaBases()`,
`geraContabilizacao()` em `cor_media.prg`; o laço principal de reprocessamento de
`emovimto`/`frscomp`/`erecomp` em `cor_media2016.prg`) é **código morto** — nunca é alcançado.
Não foi investido tempo em extrair regra de negócio detalhada desse código morto, conforme
instrução; a leitura serviu apenas para **confirmar a desativação e documentar a fórmula que ele
implementava** (útil como evidência histórica da fórmula de custo médio, ver abaixo), já que é a
mesma fórmula reaproveitada na rotina ativa `MedMovelAjuste()`.

Ainda que desabilitado, o código morto de `cor_media.prg` (`AjustaMedia()`, `cor_media.prg:219-346`)
documenta a fórmula canônica de custo médio ponderado usada historicamente no GAN:

```
nValMediaCalc := (aSaldoEstoque[1] / aSaldoEstoque[2])   // valor total / quantidade total
```
(`cor_media.prg:259`, repetido em `cor_media.prg:283`)

Onde `aSaldoEstoque[1]` é o valor financeiro acumulado do estoque e `aSaldoEstoque[2]` a
quantidade acumulada — i.e., **custo médio = valor total em estoque / quantidade total em
estoque**, recalculado a cada movimento de `EMOVIMTO` cujo `MMOV` esteja na lista de tipos que
"contam" para custo médio (`regua("_medmov_mov")`, carregada em `cor_media.prg:16` como
`_tipomov`). Em cada saída (`MFUNC="S"`), valor e quantidade são apenas **subtraídos** do saldo
acumulado (não alteram a média corrente); em cada entrada (`MFUNC="E"`), são **somados**, e a
média é recalculada dividindo o novo total.

Fonte: `cor_media.prg:275-284` (código morto, mas fiel à regra documentada em `EMED_ATU` — ver
próxima seção). **[INFERÊNCIA controlada]**: como a mesma fórmula reaparece de forma idêntica na
rotina ativa `MedMovelAjuste()`, é razoável assumir que essa é a fórmula de custo médio móvel
vigente no sistema, mesmo sem ter sido encontrado o ponto de cálculo automático em tempo real.

### `rot_medmovel.prg` — ferramenta ativa de relatório e ajuste manual (via CSV)

Este é o único mecanismo **ativo** de manutenção de custo médio encontrado no escopo lido. É um
menu com duas opções (`rot_medmovel.prg:10-56`, `MenuMedMovel()`):

1. **"1 - Relatório Média Móvel"** (`MedMovelRel()`, `rot_medmovel.prg:58-301`) — extrai para CSV
   (e envia por e-mail) o detalhamento fiscal/contábil de cada entrada de mercadoria
   (`ERECOMP`/`ERENT`) no período informado, incluindo a coluna `REMEDMOVEL` (custo médio
   gravado no item da nota de entrada) e o estoque/valor atual (`ESTOQ->EQTE_ATU`,
   `ESTOQ->EVR_ATU`). É essencialmente um relatório de auditoria, não uma rotina de cálculo.
   Acesso restrito por `regua("_MEDIA_MOVEL_REL")` — usuário fora dessa régua recebe
   **"Voce nao tem permissao de acesso"** (`rot_medmovel.prg:298`).

2. **"2 - Ajuste Média Móvel"** (`MedMovelAjuste()`, `rot_medmovel.prg:1006-1219`) — importa um
   arquivo `.csv` (layout fixo: `FILIAL;SKU;MEDIAMOVEL;DATA`, `rot_medmovel.prg:1222-1225`) com
   valores de custo médio **fornecidos externamente** (provavelmente pela área contábil, dado o
   comentário original de `cor_media.prg:2` "com base no custo de estoque fornecido pela area
   contabil") e sobrescreve `ESTOQ->EMED_ATU` diretamente para cada linha do arquivo. Acesso
   restrito por `regua("_MEDIA_MOVEL_AJUSTE")`.

**Regra de negócio explícita e crítica**: não é permitido zerar a média móvel de um produto que
tem estoque:
```
IF estoq->eqte_atu > 0 .and. aMedia[nMedia][3] = 0
   AAdd(aDadosImport,{... ,"Erro – Nao permitido zerar Media Movel de Produto com Estoque"})
   Loop
ENDIF
```
(`rot_medmovel.prg:1041-1044`) — comentário no código identifica esta validação como parte do
"PPM1020 - Assessment Contábil - Pack II" (10/10/2022), ou seja, uma correção de controle
contábil relativamente recente.

Fluxo de `MedMovelAjuste()` para cada linha do CSV (`rot_medmovel.prg:1040-1191`):
1. Localiza `ESTOQ` por filial+SKU. Se não encontrado, a linha é simplesmente ignorada (sem erro
   reportado no array de log).
2. Recalcula `EQTE_ATU`/`EVR_ATU` do zero, a partir do saldo de fechamento (`ESTOQ.EQTE_INI`/`EVR_INI`)
   somado a todas as movimentações de `EMOVIMTO` do período fechado até a data informada no CSV
   (filtrando por `ECADMOV.TC_EST = 0`, i.e., apenas tipos de movimento que contam para estoque —
   mesma regra documentada em `calc_estdia.prg` no domínio de dados). Isso é uma
   **reconciliação defensiva do saldo antes de aplicar o novo custo médio**, não o cálculo do
   custo em si.
3. Sobrescreve `EMED_ATU` com o valor vindo do CSV (`aMedia[nMedia][3]`) e recalcula
   `EVR_ATU := EQTE_ATU * novo_custo`.
4. **Gera dois lançamentos de estorno em `EMOVIMTO`** para deixar rastro contábil da mudança de
   custo: um de saída (`MMOV := "IY"`, `MFUNC := "S"`) pelo saldo/valor **antigo**, e um de
   entrada (`MMOV := "IX"`, `MFUNC := "E"`) pela mesma quantidade ao **novo** valor — só quando
   `(nQtd + nSaldoValorAntigo) <> 0 .AND. nSaldoValorAntigo <> nNovoSaldoValor`
   (`rot_medmovel.prg:1104-1137`). Isso preserva a auditabilidade do ajuste de custo diretamente
   no livro-razão de movimentações (`EMOVIMTO`), com usuário fixo `"AJUSTE"`.
5. Recalcula novamente `EQTE_ATU`/`EVR_ATU`/`EMED_ATU` a partir de `EMOVIMTO` (dessa vez até a
   data corrente, não a data do CSV) para consolidar o efeito dos dois lançamentos de estorno.
6. Ao final, gera um relatório CSV de todas as linhas processadas com status `"OK"` ou o erro
   específico, envia por e-mail (`Rel_process_import`, `rot_medmovel.prg:1390-1423`) para a lista
   configurada em `regua("_MEDIA_MOVEL_EMAILS")`.

Arquivo processado com erro de layout ou de validação de linha (filial não cadastrada, SKU não
encontrado, valor/data inválidos) é renomeado `.err` e gera e-mail de log de erros
(`rot_medmovel.prg:1337-1358`); arquivo processado com sucesso é renomeado `.ok`
(`rot_medmovel.prg:1338`). Mensagens literais de validação: **"Layout do arquivo incorreto!"**,
**"SKU nao encontrado: "**, **"filial nao cadastrada: "**, **"Valor Media Movel Invalido: "**,
**"Data Invalida : "** (`rot_medmovel.prg:1267-1307`).

### `calc_ultvm.prg` — não é custo médio; atualiza data da última venda

Apesar do nome do arquivo, a leitura integral confirma que esta rotina **não envolve custo**.
Comentário original do autor: "Atualiza o Estoque com a data da ultima VM. Baseado na Filial e
na Tabela" (`calc_ultvm.prg:6-7`, Mauro, 07/2002). Ela varre a tabela `VMBASE` (últimos 30 dias,
`dt=date()-30`, `calc_ultvm.prg:41`) e grava em `ESTOQ`:
- `EDT_VM` := data do último registro de venda (`VMBASE->BDT`) daquele produto/filial;
- `EDT_VMTAB` := idem, mas considerando a "filial equivalente" da tabela de venda, via uma tabela
  de depara hardcoded no próprio código-fonte: `Fil_Tab="01_91 02_96 03_97 04_98 05_99 06_95
  07_93 08_94 09_90 10_88 11_89 12_87 13_86 14_85 15_84 16_83 18_82 19_80 20_79 21_A1 22_A2"`
  (`calc_ultvm.prg:40`) — mapeia código de tabela de venda (2º par) para uma filial "dona" (1º
  par). **[INFERÊNCIA]**: como não há comentário explicando o propósito de negócio dessa
  tabela, presume-se que sirva para atribuir a venda por tabela promocional/consórcio à filial
  fisicamente responsável pelo produto, mas isso não é confirmado no código.

O arquivo tem dois caminhos paralelos: um para quando `ESTOQ` já foi migrado para Oracle
(`IsTableOracle("estoq")`, `calc_ultvm.prg:46-91` — usa uma tabela DBF temporária para achar a
última data por produto/filial, depois grava em lote) e um caminho legado equivalente em DBF puro
(`calc_ultvm.prg:92-157`). A regra de negócio (qual data é "a última venda", como a tabela é
mapeada à filial) é idêntica nos dois caminhos.

Conclusão: `EDT_VM`/`EDT_VMTAB` são campos de **suporte a relatórios de ruptura/giro** (produto
sem venda há X dias), não fazem parte do cálculo de `EMED_ATU`.

### Lacuna de investigação: cálculo automático em tempo de entrada

Nenhum dos arquivos lidos (incluindo o grep dirigido em `ganlib1-6.prg` por `custo|medio`)
contém a rotina que recalcula `EMED_ATU`/`EVR_ATU` automaticamente no momento em que uma nota
fiscal de entrada é lançada (o "motor" natural de custo médio móvel esperado em um ERP). O grep
em `ganlib1-6.prg` por `custo`/`medio` retornou apenas a família de funções `RCusto*`/`*RCusto*`
em `ganlib5.prg` (`RCusto_Reproc`, `mkRCusto`, `CustoReposicao`, `rmRCusto`, etc.,
`ganlib5.prg:44495-48705`), que — pelo nome dos parâmetros e comentários ("PPM539 RCUSTO",
"ICMS-ST") — tratam de **custo de reposição para fins de substituição tributária (ICMS-ST)**,
um conceito fiscal distinto do custo médio contábil de estoque. Não foram lidas em detalhe por
estarem fora do escopo pedido (cálculo fiscal, não custo médio de estoque) — **[INFERÊNCIA]**
quanto a essa distinção, baseada apenas nos nomes/comentários, não no corpo completo das funções.

Os únicos escritores confirmados de `EMED_ATU` no código são todos rotinas de **correção manual
ou em lote**, nunca de lançamento automático de entrada:
- `cor_est3.prg:504` — correção manual de saldo de estoque (`EMED_ATU := IF(EVR_ATU>0 AND
  EQTE_ATU>0, EVR_ATU/EQTE_ATU, 0)` — mesma fórmula valor/quantidade);
- `gan_regime.prg:2012` — ajuste ligado a regime tributário especial (`fNovaMediaMovel`);
- `re_4_lancar_ixiy.prg:84` — relançamento de movimentos de ajuste `IX`/`IY` (os mesmos tipos de
  movimento gerados por `MedMovelAjuste()`, ver acima), copiando de `RE_ESTOQ->MED_NOVO`;
- `rot_medmovel.prg:1099,1188` — já detalhado acima.

**Recomendação para quem for reimplementar**: antes de portar a "fórmula" documentada aqui como
se fosse o motor de cálculo em tempo real, é necessário localizar e ler a rotina de lançamento de
nota fiscal de entrada (candidatos prováveis, não lidos nesta análise: `gan_1.prg`,
`cor_nf_emovimto.prg`, ou uma função dentro de `ganlib1-6.prg` não capturada pelo grep porque não
contém literalmente "custo" ou "medio" no nome). **Isto precisa de validação humana** — a fórmula
`custo médio = valor total / quantidade total`, aplicada a cada entrada de mercadoria e mantida
inalterada nas saídas, está confirmada como a regra conceitual (reaparece de forma consistente em
3 rotinas independentes de correção), mas o ponto exato de cálculo automático não foi encontrado.

---

## Reserva de Estoque (Reserva Técnica)

O sistema chama esse mecanismo de **"reserva técnica"** — termo usado consistentemente nos
comentários de código (`res_tecn.prg`, `restec.prg`, `ApagaReservaTecnica`). A tabela principal é
`ESTOQRES` (documentada em `docs-claude/data-model/04-estoque-movimentacao-wms.md`), e os campos
agregados `ESTOQ.BLOQ1`/`BLOQ2` e `ESTOQLOC.LBLOQ1`/`LBLOQ2` guardam, respectivamente, o total
reservado no cabeçalho de estoque e o total reservado por localização (rua/box) — ambos
recalculáveis a partir do somatório dos registros de `ESTOQRES` (mecanismo de autocorreção, ver
abaixo).

### Criação/atualização de reserva — `postReservation()` (`api-reservation.prg:14-320`)

API JSON (`POST`/`PUT`) usada por canais de venda (loja, e-commerce, app do vendedor) para
reservar produto para um pedido antes da baixa efetiva em `EMOVIMTO`. Parâmetros de entrada:
`storeId` (filial), `priceList` (tabela de venda), `orderId` (identificador do pedido/sessão),
opcionalmente `salesMan`/`login` (vendedor/usuário) e `items` (array de `{sku, quantity}`).

**Validações de entrada** (todas acumulam erros em vez de abortar na primeira falha —
`api-reservation.prg:57-180`), com mensagens literais:
- Filial ausente/vazia ou fora de `regua("_FILIAIS")` → **"Filial incorreta"**;
- Filial presente em `regua("_FILIALDESATIVADA")` → **"Filial [xxx] desativada"**;
- Tabela fora de `regua("_TABELAS")` → **"Tabela incorreta"**;
- `orderId` ausente → **"Parametro orderId nao informado"**; vazio → **"Parametro orderId
  vazio"**;
- `login` ausente ou com tamanho diferente de 7 → **"Login invalido"**;
- `items` ausente ou vazio → **"Itens invalidos"** / **"Parametro items nao informados"**;
- por item: SKU não encontrado em `MAT` → **"item [i] - sku nao encontrado [sku]"**; SKU sem
  preço na tabela informada (`FTABPR`) → **"item [i] - sku [sku] nao precificado na tabela
  [tabela]"**; sem SKU → **"item [i] - sem sku"**; quantidade inválida (≤0 ou não numérica) →
  **"item [i] - quantidade invalida"** / **"item [i] - quantidade nao informada"**.
- Itens cujo SKU comece com um prefixo listado em `regua("_SERVICOS")` são **ignorados** (não
  reservam estoque — são serviços, não mercadoria física), `api-reservation.prg:153-155`.

**Tratamento de conjuntos/kits (`trataCJ`, `api-reservation.prg:667-774`)**: se algum item tem
`SKU[3:4] == "CJ"` (posições 3-4 do código = "CJ"), o item é expandido nos seus componentes reais
via `ECADSTRU` (`STRU->SPROD`/`SAPL`), multiplicando a quantidade pedida pelo fator de aplicação
(`SAPL`) de cada componente, e somando quantidades quando o mesmo componente aparece em mais de
um kit do pedido. Ou seja, **a reserva nunca é feita para o código do "kit" em si, sempre para os
produtos físicos que o compõem**.

**Algoritmo em dois ciclos** (`api-reservation.prg:189-279`) — típico padrão "validar tudo antes
de gravar qualquer coisa", sem usar transação de banco explícita:
1. **Ciclo 1**: para cada item, verifica se a quantidade solicitada já está totalmente reservada
   (mesma reserva pré-existente, identificada por `ESTOQRES` índice 2 = `RTAB+RCOD+RSESSAO`) — se
   sim, `Loop` (nada a fazer). Senão, calcula estoque disponível via `QtdDispRuaA()` (rua "A",
   loja/CD padrão) — ou, para a filial especial `"6V"`, via `QtdDisponivel("T",,.T.)` — e se
   `(disponível + já_reservado) < quantidade_pedida`, verifica a regra de "dias de pack" (ver
   abaixo); se não se aplicar, registra erro **"sku [sku] - sem estoque disponivel"**.
2. **Ciclo 2** (só executa se não houve erro no ciclo 1): para cada item, efetivamente grava a
   reserva — incrementa `QLOC->LBLOQ1` e `ESTOQ->BLOQ1` em `(quantidade_pedida -
   quantidade_já_reservada)` (nunca deixa ir negativo, `Max(0, ...)`), e cria/atualiza o registro
   em `ESTOQRES` (rua fixa `"A"`/box `"01"`, ou `"T"`/`"01"` para a filial especial `6V`).
   `RTIME` é gravado como `AAAAMMDDHHmm` (`Val(DTOS(Date())+StrTran(Left(Time(),5),":",""))`) —
   este é o campo usado depois para calcular a idade da reserva.

#### Regra de exceção — "dias de pack" (venda sem lock físico)

```
If (nQtdDisp + nQtdJaReservada) < nQtd
   If PegaDiasPack( 1, cFilial, cProduto ) <= 0
      AAdd( aErro, "sku ["+aItens[i]["sku"]+"] - sem estoque disponivel" )
      Loop
   EndIf
EndIf
...
If nCiclo == 2 .and. Len(aErro) == 0
   If PegaDiasPack( 1, cFilial, cProduto ) <= 0
      ... (grava BLOQ1/QLOC e ESTOQRES) ...
   EndIf
EndIf
```
(`api-reservation.prg:226-271`)

`PegaDiasPack()` (`ganlib5.prg:39751-39801`) lê `EDIASPACK.DDIASPACK` por empresa+filial+produto
— um parâmetro cadastrado de "quantos dias esse produto pode ser vendido/empacotado mesmo sem
estar fisicamente disponível" (provavelmente ligado a reposição programada/cross-docking —
**[INFERÊNCIA]**, não há comentário explicando a semântica de negócio de `EDIASPACK` em si).

**Consequência importante**: quando `DDIASPACK > 0` para aquele produto/filial, (a) a falta de
estoque **não gera erro** na validação — o pedido é aceito; mas (b) o bloco de gravação da
reserva (incremento de `BLOQ1`/`LBLOQ1` e `ESTOQRES->(DbAppend()/RLock())`) **também não
executa**, porque está dentro do mesmo `If PegaDiasPack(...) <=0`. Ou seja: **para produtos com
dias de pack configurados, a API retorna sucesso (`'{ "reservado com sucesso" }'`) sem criar
nenhum registro de reserva nem bloquear estoque**. Isso é coerente com a ideia de que o produto
será reabastecido a tempo, mas significa que consultas subsequentes a `ESTOQRES`/disponibilidade
não vão "enxergar" esse compromisso de venda. **Precisa de validação humana** antes de reimplementar
— confirmar se esse comportamento é intencional (venda garantida por reposição futura) ou uma
lacuna de rastreabilidade.

### Consulta de disponibilidade — `QtdDisponivel()`/`QtdDisp()` (`ganlib1.prg:58074-58269`)

Função central de cálculo de "quanto posso vender/reservar agora". Para a rua padrão `"A"`
(usada pela reserva técnica), o cálculo evolui para o ramo de rua específica
(`ganlib1.prg:58224-58259`), que soma `ESTOQLOC.LQTE_ATU` de todos os boxes da rua "A" daquele
produto/filial e **subtrai `LBLOQ1` e `LBLOQ2`** (ambos tratados como zero se negativos, e
zerados também quando `lLimiteRuaM=.T.`):
```
nQte += qloc->lqte_atu - IIf(qloc->lbloq1<0 .OR. lLimiteRuaM, 0, qloc->lbloq1) ;
                        - IIf(qloc->lbloq2<0 .OR. lLimiteRuaM, 0, qloc->lbloq2)
```
(`ganlib1.prg:58245-58247`, variante Oracle equivalente em `ganlib1.prg:58238-58241` usando
`GREATEST(lbloq1,0)`/`GREATEST(lbloq2,0)` agregados via `SUM`). Ou seja:
**disponível = saldo físico na rua − reservado tipo 1 − reservado tipo 2**, nunca negativo
(salvo `lPermiteNegativo=.T.`, usado internamente para os cálculos de saldo residual de
`ApagaReservaTecnica`/consistência).

Para o cálculo "consolidado" (todas as ruas, quando `cRua` é vazio — não é o caso da reserva mas
é usado em outras telas de disponibilidade), a fórmula desconta explicitamente as quantidades
em cada localização "reservada/bloqueada" fisicamente (demonstração, danificado, ruas
especiais) mas **não** desconta `BLOQ1`/`BLOQ2` diretamente nesse ramo — a reserva técnica só é
descontada no nível de rua específica (`ganlib1.prg:58152-58173`). `QtdBloqDanif()`
(`ganlib5.prg:37855-37920`) é uma função auxiliar que devolve `ESTOQ->BLOQ1`/`BLOQ2`/`EDANIF`/`ELOCQ`
já líquidos de eventuais valores replicados na rua `T` (regra especial do CD Extrema, filiais
`14`/`6V` — tratamento paralelo detalhado no código mas fora do foco de negócio central desta
seção).

### Cancelamento/liberação de reserva — `deleteReservation()` (`api-reservation.prg:326-525`)

API que recebe `priceList`, `orderId` e opcionalmente `items` (se omitido, cancela **todas** as
reservas daquele pedido — consulta `ESTOQRES` por `RSESSAO=orderId`, seja via SQL direto quando
`estoqres` já está em Oracle, seja via `DbSetOrder(3)+DbSeek` no caminho DBF legado,
`api-reservation.prg:420-450`). Para cada item encontrado em `ESTOQRES` (índice 2:
`RTAB+RCOD+RSESSAO`):
1. Grava log de auditoria (`GravaLogEstoqRes("N")`);
2. Apaga o registro de `ESTOQRES` (`DbDelete`);
3. Decrementa `ESTOQ->BLOQ1` e `QLOC->LBLOQ1` na quantidade da reserva removida (sempre
   `Max(0, ...)`, nunca negativo).

Se a reserva não é encontrada, o código **não gera mais erro** — há um bloco inteiro comentado
(`api-reservation.prg:496-503`) que antes gerava `"Reserva nao encontrada - Tabela:... Produto:...
Id Pedido:..."`, desativado por dois ajustes datados de 29/09/2021 e 30/09/2021 ("Sustein - Ajuste
para erro na impossibilidade de deletar reserva" / "... para desconsiderar caso a reserva tenha
sido derrubada pelo restec") — **confirma explicitamente, no próprio código, que é esperado e
normal que uma reserva já tenha sido derrubada automaticamente pelo `res_tecn` (job de expiração,
ver abaixo) no momento em que o cancelamento explícito chega**, e isso não deve ser tratado como
erro.

### Consulta de reserva — `getReservation()` (`api-reservation.prg:531-659`)

Dado um `orderId`, devolve o cabeçalho (`priceList`) e os itens reservados
(`quantity`, `sku`, `street` [rua], `login` [usuário que reservou], `timePlaced` — reconstituído a
partir de `RTIME` no formato `AAAA-MM-DDTHH:MM:00`). Se não há reserva para o pedido:
**"Reserva nao localizada"**.

### Duração da reserva e liberação automática de reserva expirada

**Não existe expiração "passiva"/automática por trigger de banco** — a expiração é implementada
por um **job em lote (`res_tecn.prg`)**, que deve rodar periodicamente (`GravaJob("res_tecn")` ao
final, mesmo padrão de controle de execução único usado em outras rotinas batch do GAN, ex.
`rev_aa.prg`, `calc_ultvm.prg`). Enquanto o job não roda, uma reserva "vencida" continua ocupando
`BLOQ1`/`ESTOQRES` normalmente.

**Parâmetro de duração**: régua `GANREGUA._RESERVATECNICA`, em **horas** (inteiro entre 1 e 9999),
administrável pela tela `restec.prg` (`restec.prg:18`: `"Horas para cancelar reserva"`). Existe
um segundo parâmetro, `_RESERVATECNICA_HUB`, com o mesmo formato, usado para prazos diferenciados
de reservas ligadas ao HUB logístico (ver abaixo). **O valor efetivo em produção não está no
código-fonte (é dado de configuração em `GANREGUA`)** — precisa ser consultado no ambiente para
saber o prazo real vigente.

`f_DtCorte_ResTec()` (`res_tecn.prg:715-764`) converte esse número de horas em uma **data/hora de
corte** no formato `AAAAMMDDHHmm` (mesmo formato de `ESTOQRES.RTIME`), considerando corretamente
virada de dia (subtrai o total de segundos do "agora" e retrocede quantos dias forem necessários).
Toda reserva com `RTIME` anterior a esse corte é candidata a expiração.

**Critérios de expiração aplicados pelo job (`res_tecn.prg:346-568`, iterando por todo
`ESTOQRES`)** — uma reserva é marcada para liberação (`lTirarReserva := .T.`) quando **qualquer**
uma destas condições é verdadeira:

1. **Reserva "órfã" de sessão vazia**: se `RSESSAO` está vazio e é uma reserva de NF-e cancelada
   (`RRESNFE`), libera direto. Senão, busca o pedido correspondente em `FCARPED`; se o pedido não
   existe (`eof()`) OU (a reserva já passou do corte de horas **e** o pedido não é
   Click&Collect/retirada em loja **ou** a data do pedido (`FCARPED->CPDT`) é anterior a
   `Date() - regua("_DIASDERRUBACC")` — parâmetro de dias específico para pedidos
   Click&Collect/retira-loja) → libera. (`res_tecn.prg:356-379`)
2. **Reserva feita pelo App do Vendedor** (identificada por `RSESSAO` com 24 caracteres — tamanho
   de um ObjectId do MongoDB) e ainda não faturada → libera sempre que passou do corte de horas
   padrão (`res_tecn.prg:376-378`).
3. **Reservas de e-commerce/marketplace** (`RSESSAO` prefixado `"AZ_"`):
   - Se prefixo específico `"AZ_HB"` **e** `RTAB == "FI"` (regra do HUB logístico) → usa o corte
     de horas de `_RESERVATECNICA_HUB` (mantido por mais tempo, comentário explícito: "Manter a
     reserva do HUB para garantir o estoque", `res_tecn.prg:10`);
   - Senão (processo normal `AZ_`) → usa o corte de horas de `_RESERVATECNICA`.
   (`res_tecn.prg:381-388`)
4. **Registro órfão/inconsistente**: `RTAB` em `58,71,92,FI,PS,AT` + tabelas de loja
   (`regua("_TABELAS_LOJA")`), sem `RUSER` preenchido, `RSESSAO` numérica válida, e **sem**
   correspondência em `TERRAINHD` (tabela de integração Terra/e-commerce) → libera
   (`res_tecn.prg:389-396`).
5. **Regra especial `RTAB="LC"`** (provável "Loja/Consumo" — **[INFERÊNCIA]**, sigla não
   documentada no código): se a sessão **não** começa com `"LC"`, expira após **5 horas** de
   tempo decorrido no mesmo dia (`elaptime(...) > "05:00:00"`, comparação numérica `>500` após
   remover os `:`, `res_tecn.prg:397-406`); se a sessão **começa** com `"LC"`, o limiar é
   praticamente nunca atingido em operação normal (`>10000`, equivalente a mais de 100 horas
   decorridas, `res_tecn.prg:408-417`) — na prática, reservas `"LC"` de sessão `"LC"` **quase
   nunca expiram por essa regra específica** (dependem das outras regras de corte por horas).
6. **`RTAB="XX"` com `"DCATO_"` na sessão** ("Salafia DC_NO_ATO_DO_RECEBIMENTO" — devolução no
   ato do recebimento, comentário do autor) e data (`RTIME`, 6 primeiros dígitos = `AAAAMM`... na
   verdade parece comparar `AAAAMMDD` truncado, ver `res_tecn.prg:419`) anterior a hoje → libera.
7. **`DerrubaReservaTecnicaPedido()`** (`res_tecn.prg:796-852`): reserva ligada a um pedido que
   não existe mais em `FCARPED` (quando há número de pedido válido), ou cujo item já foi
   efetivamente "packeado" (`FCARP_CP->dPack()` = verdadeiro) em `FCARP_CP` → libera. Comentário
   do autor explicita o motivo: **"Equiparar a regra para 'derrubar' Reserva Técnica que está no
   Ctrl+L+V do módulo 'loja.xhb' ... e o 'res_tecn'"** — ou seja, esta função existe para manter
   duas rotinas distintas do sistema (uma interativa de loja, outra batch) com a mesma regra de
   quando uma reserva deve cair.
8. **Filial `Cajamar II` (`cCdSP()`, código `"33"`) nunca deve ter reserva técnica** — deve
   estar sempre em `Cajamar I` (`"63"`) — qualquer reserva encontrada nessa filial é sempre
   liberada, independente de tempo (`res_tecn.prg:429-431`, comentário: "CH0135755 Estoque
   Negativo").
9. **Exceção — reservas de PDC nunca expiram por tempo**: sessões prefixadas `"PDC_"` (comentário
   do autor: "Nunca derrubar a reserva técnica de um PDC") só são liberadas se o registro
   correspondente não existir mais em `PDEVCOMP` (`res_tecn.prg:433-444,549-560`).
10. **Exceção — reservas de FBA (Amazon Fulfillment) nunca são liberadas por este mecanismo**,
    em nenhuma hipótese: `ApagaReservaTecnica()` (a rotina que efetivamente executa a baixa,
    chamada por `libreserva()`) retorna imediatamente se `"FBA_PREENVIO" $ ESTOQRES->RSESSAO`
    (`ganlib4.prg:10991-10993`), com comentário explícito: **"A Reserva Técnica do processo FBA
    só pode ser excluída pela rotina fba_preenvio.prg"**. Esta é uma regra de proteção
    recentemente adicionada (comentário datado "DMND0002177 ... 05/06/2026").

Quando `lTirarReserva` é verdadeiro, o job chama `libreserva(rcod, rsessao, rtab)`
(`ganlib1.prg:12997+`, que por sua vez localiza os registros de `ESTOQRES` correspondentes e
chama `ApagaReservaTecnica("E")` para cada um) — a mesma rotina de baixa usada pelo cancelamento
explícito via API, então o efeito colateral (decremento de `BLOQ1`/`LBLOQ1`, exclusão do
registro de `ESTOQRES`, log em `ESTOQRES_LOG`) é idêntico ao de `deleteReservation()`.

### Autocorreção de consistência (parte do mesmo job `res_tecn.prg`)

Depois de processar as expirações, o job faz uma **auditoria e correção de integridade** entre
`ESTOQRES`, `ESTOQLOC.LBLOQ1` e `ESTOQ.BLOQ1`:

1. **`DerrubaLocacaoOrfa()`** (`res_tecn.prg:859-985`): localiza combinações produto/rua/box em
   `ESTOQLOC` com `LBLOQ1 > 0` **sem nenhum detalhe correspondente em `ESTOQRES`** (bloqueio
   "órfão" — sobrou reserva na tabela de saldo mas não há o registro de detalhe que a
   originou) e **zera `LBLOQ1`** para esses casos, registrando um log detalhado
   (`LogTxt(...,"restecn_lbloq1")`) antes de zerar, e reconsolidando o estoque
   (`SelEstoq()`).
2. **Recomputo total de `ESTOQ.BLOQ1`** (`res_tecn.prg:606-673` caminho DBF, `res_tecn.prg:675-699`
   caminho Oracle): para cada produto/filial, soma a quantidade de **todos** os registros
   remanescentes em `ESTOQRES` (excluindo ruas configuradas em `regua("_RUARESTEC_FORA")`) e
   **sobrescreve `BLOQ1`** com esse total, corrigindo qualquer drift acumulado por bugs/edge
   cases dos incrementos/decrementos individuais. O mesmo é feito por rua/box em `ESTOQLOC.LBLOQ1`.
   Este é, na prática, o mecanismo de "verdade eventual" do sistema: mesmo que os incrementos
   pontuais de `BLOQ1` acumulem erro, o job periódico realinha tudo a partir do somatório real de
   `ESTOQRES`.
3. **Purga de log antigo**: remove registros de `ESTOQRES_LOG` com mais de
   `regua("_LOG_ESTOQRES_DIAS")` dias (`res_tecn.prg:701-705`).

### Ferramentas correlatas não lidas em profundidade (fora do escopo original, mencionadas por completude)

- `monitora_reserva.prg` — tela de consulta/monitoramento de reservas (não expira nada
  automaticamente; é só visualização).
- `cancelareserva.prg` — tela interativa de cancelamento **manual** de reserva por
  gerente/vendedor de loja, com controle de horário de pausa (`regua("_PAUSACANCRESERVA")`) e
  liga/desliga geral via `regua("_CANCRESERVAATIVO")`. Não implementa expiração por tempo, é
  cancelamento sob demanda humana.

---

## Inventário Físico

### `inventerc.prg` — inventário de mercadoria de terceiros em filiais fechadas (não é o inventário físico geral)

Leitura integral confirma que este arquivo **não é uma rotina de contagem física geral de
estoque**. O comentário de cabeçalho do próprio autor já avisa o escopo real: *"Função para
seleção de produtos para inventário de rua D, transforma os produtos em terceiros para rua B3
como perda."* (`inventerc.prg:4-6`).

Fluxo de negócio real:
1. Acesso restrito a uma lista hardcoded de usuários (`_JORGE_TAKASHI_RENATOS_JOAOP_ROBSONM`,
   comentário no código já sinaliza isso como problema a corrigir: "SR9226138 - Retirada de
   Hardcode de usuarios desligados dos fontes do GAN") mais `regua("_DESENV")`. Fora dessa lista:
   **"acesso nao permitido"** (`inventerc.prg:27`).
2. Usuário informa uma filial. **Só filiais já fechadas/desativadas são aceitas** — lista também
   hardcoded no código: `"_17_30_53_54_"` (`inventerc.prg:58`). Se a filial informada não está
   nessa lista: **"A filial informada nao esta desativada ^ Nao podemos prosseguir"**
   (`inventerc.prg:59` — nota: a redação da mensagem tem uma dupla negação um pouco confusa;
   semanticamente significa "essa rotina só processa filiais já fechadas").
3. Lista os produtos com saldo em `ETERC` (estoque de terceiros/consignação) do tipo `"E"`
   (entrada, presume-se — **[INFERÊNCIA]**, `RTIP` não documentado em detalhe) e quantidade
   diferente de zero para aquela filial.
4. Operador seleciona interativamente quais itens processar (pode digitar uma quantidade
   diferente da quantidade total do saldo de terceiros, recalculando o valor proporcionalmente:
   `nValor := (nvalor * cQtd) / Val(...)`, `inventerc.prg:143`).
5. Ao confirmar, `EfativaMovPerda()` (`inventerc.prg:171-268`) é chamada para cada item marcado:
   - Garante um registro em `ESTOQLOC` na rua `"B"`/box `"03"` com saldo zerado (comentário do
     autor: *"não vou armazenar a quantidade na tabela estoq pois não haverá a movimentação em
     si, será uma entrada e saída ou seja o saldo final na rua P será o mesmo. Será criado um
     registro no estoqloc com saldo zerado."* — nota: o comentário menciona rua "P" mas o código
     efetivamente usa rua "B"/box "03", uma **inconsistência entre comentário e código** digna de
     nota, `inventerc.prg:187-199`);
   - Grava **dois** lançamentos em `EMOVIMTO`, um de entrada (`MMOV := "I6"`, `MFUNC := "E"`) e
     um de saída (`MMOV := "I7"`, `MFUNC := "S"`), ambos com a **mesma data retroativa fixa**
     `31/08/2010` (comentário: "Data retroativa em relação a filiais fechadas",
     `inventerc.prg:212`) — ou seja, o efeito líquido em `EMOVIMTO` é neutro em quantidade (entra
     e sai a mesma quantidade), mas serve para gerar rastro contábil/fiscal do evento;
   - Debita a quantidade/valor do saldo de terceiros em `ETERC` (`RQTE`/`RVAL`);
   - Grava o histórico em `ETERCMOV` (linha de movimento) e `ETERC_FICH` (ficha/documento da
     movimentação), usando um número de documento sequencial obtido por `pegaid("INVTERC")`.

Ou seja, a regra de negócio real de `inventerc.prg` é: **"dar baixa contábil, como perda, em
saldo de mercadoria de terceiros que ficou parado em filiais já fechadas"** — um processo pontual
de encerramento operacional, não o ciclo de contagem física periódica de estoque próprio.

### Inventário físico "de verdade" (`EINV`) — fora do escopo lido, pista para investigação futura

A tabela que representa contagem física de inventário (etiquetas de contagem por produto/rua/box,
campo `QESTOQ` = quantidade contada) é `EINV`, conforme já registrado em
`docs-claude/data-model/04-estoque-movimentacao-wms.md`. O uso dela está concentrado em
`gan_wms.prg` (5263 linhas) e `gan_1.prg` (arquivo gigante), **nenhum dos dois fazia parte do
escopo de leitura desta tarefa**. Uma checagem pontual (grep + leitura de um trecho, não leitura
integral) em `gan_wms.prg` mostra:
- Criação de "etiquetas" de inventário em `EINV` por produto/rua (`gan_wms.prg:1873-1970`),
  vinculadas a um cabeçalho de parâmetros de inventário `EINV_PAR` (data, filial, contador de
  etiqueta `PNETIQ`);
- Integração com WMS externo via tabelas `INVENT_WISGAN_CAB_B`/`INVENT_WISGAN_CAB_C`, comparando
  quantidade do GAN (`QT_GAN`, ou `QT_RE` para a filial `33`) com a quantidade informada pelo WMS,
  por produto e rua (`gan_wms.prg:2487-2600`);
- Existem relatórios chamados literalmente **"RELATORIO DE DIVERGENCIA DE INVENTARIO ESTATICO
  WMS"** (sintético e analítico, `gan_wms.prg:3969,4398,4686`), confirmando que **existe, sim, um
  fluxo de comparação sistema × contagem física**, mas o texto exato de como a divergência é
  tratada (ajuste automático vs. aprovação manual) **não foi determinado** nesta análise — só foi
  possível confirmar que o dado é comparado e reportado, não como a divergência é resolvida.

**Isto precisa de validação humana / investigação adicional** antes de qualquer reimplementação:
recomenda-se uma leitura dedicada de `gan_wms.prg` (seção de inventário, por volta das linhas
1800-4700) e do processo de fechamento de inventário em `gan_1.prg`, fora do escopo desta tarefa.
Marcado integralmente **[INFERÊNCIA]** — não houve tempo/escopo para confirmar como divergências
de inventário físico são efetivamente tratadas (ajuste automático de `ESTOQ`/`EMOVIMTO` vs.
fluxo de aprovação).

---

## `rev_aa.prg` — rotina de consistência/reconstrução de estoque

Rotina batch (mesmo padrão `IsRunning()`/`GravaJob()` das demais rotinas de manutenção deste
domínio) com 4 etapas sequenciais, sempre com um caminho Oracle (`DELETE ... WHERE ROWID NOT IN
(SELECT MIN(ROWID) ... GROUP BY ...)`) e um caminho DBF legado equivalente (varredura ordenada
detectando chave repetida):

1. **Etapa 1** — remove registros duplicados de `ECADMAT` (cadastro de material) por
   `MFAB+MCOD`, mantendo apenas um. **Só executa se `regua("_MDMATIVO")` não indicar "SIM"**
   (comentário: "MDM Bloqueio" — quando o MDM, *Master Data Management*, está ativo, a
   deduplicação local é desabilitada porque o cadastro passa a ser fonte única externa),
   `rev_aa.prg:16-22`.
2. **Etapa 2** — remove registros duplicados de `ESTOQ` por `EEMP+EFIL+EFAB+ECOD`.
3. **Etapa 3** — remove registros duplicados de `ESTOQLOC` por `LFIR+LFIL+LCOD+LRUA+LBOX`.
4. **Etapa 4** — para cada filial cadastrada em `GANEMP`, varre `EMOVIMTO` dos **últimos 90 dias**
   (`date()-90`, `rev_aa.prg:94`) e, para cada combinação produto/filial encontrada que **não
   tenha** registro correspondente em `ESTOQ` ou `ESTOQLOC`, **cria** o registro ausente (com
   saldo zero, apenas para existir a "casca" do cadastro de estoque) —
   `estoq->(dbappend())`/`qloc->(dbappend())`, `rev_aa.prg:106-123` (caminho Oracle) e
   `rev_aa.prg:144-157` (caminho DBF).

Em resumo: **etapas 1-3 são deduplicação de chave primária "lógica"** (proteção contra
duplicidade que não deveria existir dado o desenho de índice único, mas aparentemente já ocorreu
em produção o suficiente para justificar uma rotina de limpeza periódica); **etapa 4 é
reconciliação "para frente"**, garantindo que todo produto que teve movimentação recente em
`EMOVIMTO` tenha, de fato, um registro correspondente em `ESTOQ`/`ESTOQLOC` (evitando erros de
"registro não encontrado" em telas/relatórios que dependem de `ESTOQ` existir).

**Sobre o nome "REV_AA"**: não foi encontrado, em todo o arquivo ou em referências a ele em outros
`.prg` (`grep -rn "rev_aa"` retornou apenas o próprio arquivo e uma referência não relacionada,
`GravaJob("rev_aa2")` em `rmat_ant.prg:52`, para uma rotina homônima-mas-diferente que não foi
lida), nenhuma explicação do significado da sigla "aa". **[INFERÊNCIA]**: dado o padrão de outros
nomes de arquivo `rev_*.prg` no repositório (`rev_ini.prg`, `rev_mov.prg`, `rev_libpr.prg`,
`rev_cct.prg`, etc.), "rev" provavelmente abrevia "revisão", mas "aa" não pôde ser associado a
nenhum termo de negócio identificável a partir do conteúdo lido. Recomenda-se perguntar à equipe
de negócio/desenvolvimento original antes de nomear o equivalente Java.

---

## Resumo de mensagens de erro/alerta citadas literalmente

| Contexto | Mensagem literal | Fonte |
|---|---|---|
| Custo médio (desabilitado) | `ROTINA DESABILITADA` | `cor_media.prg:26`, `cor_media2016.prg:22` |
| Custo médio (desabilitado) | `Sistema em manutencao, nao pode acessar nesse momento.` | `cor_media.prg:22` |
| Custo médio (desabilitado) | `Documento nao localizado, verifique.` | `cor_media.prg:123` |
| Custo médio (desabilitado) | `Documento anterior a 2012 nao pode ser alterado, verifique.` | `cor_media.prg:131` |
| Ajuste média móvel | `Erro – Nao permitido zerar Media Movel de Produto com Estoque` | `rot_medmovel.prg:1042` |
| Ajuste média móvel | `Layout do arquivo incorreto!` | `rot_medmovel.prg:1267` |
| Ajuste média móvel | `Nenhum arquivo encontrado` | `rot_medmovel.prg:1034` |
| Relatório média móvel | `Voce nao tem permissao de acesso` | `rot_medmovel.prg:298,1216` |
| Reserva (API) | `Filial [xxx] desativada` / `Filial incorreta` | `api-reservation.prg:61,64` |
| Reserva (API) | `Tabela incorreta` | `api-reservation.prg:74` |
| Reserva (API) | `Parametro orderId nao informado` / `Parametro orderId vazio` | `api-reservation.prg:87,84` |
| Reserva (API) | `Login invalido` | `api-reservation.prg:108` |
| Reserva (API) | `item [i] - sku nao encontrado [sku]` | `api-reservation.prg:161` |
| Reserva (API) | `item [i] - sku [sku] nao precificado na tabela [tabela]` | `api-reservation.prg:163` |
| Reserva (API) | `sku [sku] - sem estoque disponivel` | `api-reservation.prg:228` |
| Reserva (API) | `{ "reservado com sucesso" }` / `{ "reserva excluida com sucesso" }` | `api-reservation.prg:304,511` |
| Reserva (API) | `Reserva nao localizada` | `api-reservation.prg:602` |
| Inventário terceiros | `acesso nao permitido` | `inventerc.prg:27` |
| Inventário terceiros | `A filial informada nao esta desativada ^ Nao podemos prosseguir` | `inventerc.prg:59` |
| Inventário terceiros | `Nao foram encontrados produtos com saldo para movimentacao nesta filial` | `inventerc.prg:96` |
| Reserva técnica (config) | `Horas para cancelar reserva` (prompt, 1-9999) | `restec.prg:18` |

---

## Pontos que exigem validação humana antes de virar código Java

1. **Onde e como `EMED_ATU` é recalculado automaticamente na entrada de mercadoria** — não
   localizado no escopo lido; é o item mais crítico em aberto desta análise (ver
   [Lacuna de investigação](#lacuna-de-investigação-cálculo-automático-em-tempo-de-entrada)).
2. **Comportamento de "venda sem lock físico" via `EDIASPACK`** — confirmar se é intencional que
   nenhuma reserva seja persistida quando `DDIASPACK > 0`, e como o sistema evita overselling
   nesse cenário (talvez dependa de outro controle não coberto nesta leitura).
3. **Valor real, em produção, de `GANREGUA._RESERVATECNICA` e `_RESERVATECNICA_HUB`** (horas) —
   é dado de configuração, não está no código-fonte.
4. **Tratamento de divergência em inventário físico (`EINV`)** — confirmado que existe comparação
   sistema × WMS e relatório de divergência, mas não foi determinado, dentro do escopo desta
   tarefa, se o ajuste final é automático ou depende de aprovação manual. Requer leitura dedicada
   de `gan_wms.prg`/`gan_1.prg`.
5. **Semântica de negócio de `EDIASPACK`, `RTAB="LC"`, e o significado de "aa" em `rev_aa.prg`**
   — nenhum desses três pôde ser confirmado a partir do código-fonte lido; recomenda-se checar
   com a equipe de negócio original.
6. **Inconsistência entre comentário e código em `EfativaMovPerda()`** (`inventerc.prg:187-199`)
   — comentário menciona rua "P", código usa rua "B"/box "03"; confirmar qual é o comportamento
   correto antes de portar.
