# Regras de Negócio — Manutenção de Tabela de Preço (FTABPR) e Tabela de Celular (FTABCEL)

> Sub-tema da Fase 2 (regras de negócio), escopo: rotinas batch de manutenção/replicação de
> `FTABPR` (`confmatpr.prg`, `gertb_mp.prg`, `rot_dir.prg`) e o módulo de importação/preço de
> celular (`imp_celular.prg`, `FTABCEL`). Complementa o modelo de dados já reconstruído em
> [data-model/10-precos-frete-parametros.md](../data-model/10-precos-frete-parametros.md).
>
> Metodologia: leitura integral de `confmatpr.prg` (217 linhas), `gertb_mp.prg` (857 linhas),
> `rot_dir.prg` (271 linhas) e `imp_celular.prg` (801 linhas). Para as bibliotecas gigantes
> `ganlib1-6.prg`, foi feito `grep` de `ftabpr->`/`ftabcel->`/`ftabven->` combinado com
> `replace|:=` para localizar pontos de gravação, seguido da leitura integral do corpo das
> funções relevantes encontradas: `rtabelaE` (`ganlib6.prg:10073-10381`, motor central de
> recálculo, chamado por `confmatpr.prg`), `GravaNovoPrecoEtiqueta` (`ganlib3.prg:58630-58735`),
> `rtabelal` (`ganlib5.prg:22298-22456`), `ProcessaRajadaGravarPreco`/`fGravaPreco`
> (`ganlib5.prg:22458-23330`, motor de gravação via tela/agendamento/rajada) e a função legada
> `rtabela` (`ganlib2.prg:84567-84659`, predecessora de `rtabelaE`, aparentemente ainda presente
> mas não referenciada pelos 4 arquivos do escopo). `altprserv.prg` e `recal_comis.prg` **não**
> foram relidos neste levantamento (já cobertos em Catálogo/Vendas-Comissões); são citados apenas
> como referência cruzada quando pertinente a `FTABPR`.
>
> `rot_dir.prg` tem relação real, mas **indireta**, com o tema: não recalcula preço, mas é a
> rotina diária que garante que toda tabela de preço "de loja" (`TNEG='LJ'`) tenha registro
> espelhado em todas as sub-tabelas/filiais de garantia (regra `_GARANTIA`) e de instalação
> (`GI`/`GT`) — ver seção dedicada abaixo.

---

## Visão geral: como o GAN gerencia múltiplas "cópias" de uma mesma tabela de preço

O sistema não trata `FTABPR` como uma única tabela de preço por produto — trata como uma
**matriz `BNUM` (tabela comercial) × `BFILIAL` (sub-tabela/canal) × `BCOD` (produto)**, em que a
tabela `96`/filial `00` funciona como a "tabela mestre" (loja física, preço de referência) e
diversas outras combinações `BNUM+BFILIAL` são **cópias derivadas** que precisam ser mantidas em
sincronia com a mestre sempre que preço, promoção, vigência ou condição de pagamento mudam. As
rotinas batch deste levantamento (`confmatpr.prg`, `gertb_mp.prg`, `rot_dir.prg`) existem
justamente para propagar essas cópias, porque a manutenção manual em tela (`gan_23f.prg`, fora
do escopo) e a manutenção "ao vivo" via `ProcessaRajadaGravarPreco`/`fGravaPreco` não cobrem
todas as combinações (produtos que nunca foram alterados manualmente, filiais novas, criação de
posição de estoque nova). **[INFERÊNCIA]**: esse desenho é consequência de o preço de loja física
divergir do preço do canal e-commerce (tabela `92`), do "mostruário"/"no estado"/"danificado"
(filiais `75`/`76`/`77`) e de tabelas corporativas (`_tabcorp`), sem que exista uma camada única
de "preço base + regra de ajuste por canal" — a persistência física de cada combinação é a própria
regra de negócio.

Combinações de `BNUM`/`BFILIAL` identificadas no código como "cópias" de outra:
- `96`/`00` → tabela mestre, "Loja Shopping" (ver `CriaReg()` em `gertb_mp.prg:841-851`, que
  remove a string `"LOJA SHOPPING"` da descrição ao gerar as sub-tabelas 75/76/77).
- `92`/`00` → canal **e-commerce/site**, confirmado por comentários literais em `caixa.prg:777`
  (`"Imprime o Termo de Doacao quando for pedido tabela 92 - ecomerce"`) e
  `ganlib5.prg:13780` (`"tabela 92-Site"`). Gerada/atualizada a partir da `96`/`00` por
  `confmatpr.prg`.
- `71`, `58`, `FI`, `PS` → réplicas adicionais da `92` (e da `96`), mantidas em paralelo por
  `confmatpr.prg` e por `ProcessaRajadaGravarPreco`/`fGravaPreco` sempre que a `92` muda
  (lista `aTroca := {"71","58","FI","PS"}`, `gertb_mp.prg:686`). Comentários no código
  (`gertb_mp.prg:176-177`: `"Done:WILSONAO agora tambem para a tabela FI"`,
  `"psdjenir agora tamb�m para tabela PS"`) mostram que essa lista de tabelas replicadas
  **cresceu ao longo do tempo por demanda pontual**, não por um cadastro configurável — qualquer
  nova tabela replicada exige alteração de código-fonte hardcoded em pelo menos dois lugares
  (`confmatpr.prg` e `ganlib5.prg`).
- `75` ("P" — No Estado), `76` ("M" — Mostruário), `77` ("Q" — Danificado) → sub-tabelas por
  **posição física de estoque** ("rua"), geradas produto a produto apenas quando existe saldo de
  estoque na rua correspondente (`gertb_mp.prg`, ver seção dedicada).
  Fonte: `gertb_mp.prg:341-347,411-416`.
  `[Fonte: gertb_mp.prg; confmatpr.prg; caixa.prg:777; ganlib5.prg:13780]`

---

## confmatpr.prg — Sincronização da tabela e-commerce (92) a partir da tabela mestre (96)

`confmatpr.prg` é um programa batch autônomo (`Function Main`, sem tela) que:

1. Lê todos os registros de `FTABPR` onde `BNUM='96' AND BFILIAL='00'`, excluindo produtos cujo
   prefixo (2 primeiros caracteres de `BCOD`) esteja na lista de serviços (`regua('_servicos')`)
   — ou seja, **serviços/garantias não entram nesta sincronização automática**. Em Oracle isso é
   feito via SQL direto; em modo DBF legado, via `DbSeek`/`DbSkip` completo da tabela.
   `[Fonte: confmatpr.prg:55-76]`
2. Para cada produto da tabela `96`, verifica se já existe o mesmo produto na tabela `92`/filial
   `00` (`DbSeek("9200"+bcod)`). Se existir, **só regrava se algum dos campos relevantes mudou**:
   `BPRECO1`, `BPRPROM` (preço promocional), `BDTIN`/`BDTEND` (vigência), `BCPG` (condição de
   pagamento) ou `BPROM_CPG` (condição de pagamento da promoção). Ou seja, a regra de
   sincronização é "copiar preço/promoção/vigência/condição de pagamento da 96 para a 92, mas só
   quando algum desses 6 campos divergir" — os demais ~90 campos de `FTABPR` (margens, impostos,
   comissões, custo de fornecedor etc.) **não são comparados**, apenas copiados de novo quando o
   gatilho acima dispara.
   `[Fonte: confmatpr.prg:92-117]`
3. Se o produto **não existir ainda** na tabela `92`, cria o registro inteiro por cópia de todos
   os campos do hash lido da `96` (exceto `SR_RECNO`), fixando `BNUM='92'`, `BFILIAL='00'` e
   zerando os campos de juros (`BJUR_P1/Q1/P2/Q2`) e `BRETER`.
   `[Fonte: confmatpr.prg:118-136]`
4. Sempre que houve alteração (`lAlterou92`), o programa:
   a. Busca o custo de reposição do produto (`retcustoreposicao`) e chama **`rtabelae(2,,.t.,_custo,lPAF,.t.)`** — o motor central de recálculo de margem/preço (ver seção dedicada abaixo) — sobre o registro recém-criado/alterado da tabela `92`.
   b. Depois de destravar o registro, copia **o conteúdo integral do registro `92` recalculado**
      (todos os campos, via `FieldGet`/`FieldPut` por posição) para as sub-tabelas `71` e `63`
      (mudando apenas `BFILIAL`), sem chamar `rtabelae` de novo nessas duas.
      `[Fonte: confmatpr.prg:151-173]`
   c. Em seguida repete a cópia integral para `BNUM = "71"`, `"58"`, `"FI"`, `"PS"` (todas com
      `BFILIAL="00"`), e desta vez **chama `rtabelae` novamente para cada uma** das 4 tabelas
      antes de destravar. `[Fonte: confmatpr.prg:178-205]`
   
   **[INFERÊNCIA]** — passo (b) e (c) parecem redundantes/sobrepostos: (b) grava `BNUM=92,
   BFILIAL=71/63` (ou seja, ainda dentro da tabela 92, variando a *filial*), enquanto (c) grava
   `BNUM=71/58/FI/PS, BFILIAL=00` (variando a *tabela*, mantendo filial 00). São, portanto, dois
   eixos de replicação diferentes que coexistem no mesmo laço — isso não é óbvio pela leitura
   superficial do código e merece confirmação com o time de negócio antes de portar a lógica
   (risco de a nomenclatura `BFILIAL='71'/'63'` dentro da tabela 92 ter um significado de canal
   diferente do `BNUM='71'` como tabela própria).
5. Ao final, grava o job de controle (`GravaJob('confmatpr')`), usado por outras rotinas para
   evitar execução concorrente (ver `IsRunning()` em `gertb_mp.prg`/`rot_dir.prg`, que
   `confmatpr.prg` **não** verifica — ele não tem proteção own contra execução duplicada, ao
   contrário de `gertb_mp.prg` e `rot_dir.prg`).
   `[Fonte: confmatpr.prg:212; comparar com gertb_mp.prg:34, rot_dir.prg:17]`

## gertb_mp.prg — Geração/limpeza de preço para as "ruas" de estoque (P, M, Q → filiais 75, 76, 77)

Programa batch (`Function Main`), também protegido contra execução concorrente
(`IsRunning("gertb_mp.xhb")`). Trata da criação e eliminação de linhas de `FTABPR` nas
sub-tabelas `75` ("P" — No Estado), `76` ("M" — Mostruário) e `77` ("Q" — Danificado), que
representam produto em condições físicas/comerciais diferentes do produto novo em loja.

### 1. Garante existência das sub-tabelas de garantia (75/76/77) para cada tabela de loja
Para cada tabela cadastrada em `FCADTAB` com `TNEG='LJ'` (loja) e `TNUM<>'LC'`, verifica se
existem os registros-cabeçalho (não `FTABPR`, mas `FCADTAB`) para as sub-tabelas `75`, `76` e
`77` dessa tabela; se não existirem, cria via `CriaReg()`, copiando a descrição da tabela mãe e
removendo a string `"LOJA SHOPPING"`, sufixando `_PE` (`75`), `_DM` (`76`) ou `_RQ` (`77`) e
gravando `TREFUSO` como `tnum+"PE"`/`tnum+"DM"` (repetido para `77`, aparentando ser cópia/erro
de código: a linha 850 usa `tnum+"DM"` também para a rua `77`, igual à rua `76` — **possível bug
de copy/paste não corrigido**, merece validação humana).
`[Fonte: gertb_mp.prg:38-56, 828-857]`

### 2. Às 10h, elimina itens sem saldo de estoque (janela batch)
Se a hora corrente é exatamente `10` (`Val(left(time(),2))==10` — ou seja, esta limpeza só roda
se o job cair dentro dessa janela horária, não é condicional de dados), o programa varre, por
filial (`SPARAMTO`/`PUSERD5` mapeia filial física → código de tabela de preço), todos os
registros de `FTABPR` nas sub-tabelas `75/76/77` cuja **última alteração (`BDTULTALT`) seja mais
antiga que hoje-6 dias** e cujo produto não tenha estoque físico correspondente (consulta em
`QLOC`/`ESTOQLOC` pela rua P/M/Q equivalente). Produtos "conjunto" (`SUBSTR(BCOD,3,2)='CJ'`) são
resolvidos para o produto-componente principal via `ECADSTRU` antes da checagem de estoque.
Se não há saldo, **o registro é apagado fisicamente** (`DELETE FROM FTABPR` em Oracle, ou
`dele`/`unlock` em DBF).
`[Fonte: gertb_mp.prg:82-272]`
**Regra de negócio**: um produto só permanece precificado na tabela "No Estado"/"Mostruário"/
"Danificado" enquanto houver saldo físico naquela rua; produtos sem alteração de preço há mais
de 6 dias e sem saldo são removidos da tabela de preço correspondente (não apenas desativados).

Existe também suporte a "tabela especial" via `regua('_tab_preco_PMQ')`, que permite mapear uma
filial a **tabelas de preço adicionais** além da tabela associada por `SPARAMTO->PUSERD5`
(formato do parâmetro: lista de tokens `FF_TT` onde os 2 primeiros chars são a filial e os 2
últimos, após o `_`, a tabela adicional — `SubStr(aTabPMQ[iTab],4,2)`).
`[Fonte: gertb_mp.prg:74-75, 111-118, 311-326]`

### 3. Criação de novos preços nas ruas P/Q/M a partir do saldo de `QLOC`
Para cada localização de estoque (`QLOC`/`ESTOQLOC`) com saldo positivo (`LQTE_ATU>0`) e produto
que não seja serviço, a rotina determina a sub-tabela alvo pela rua:
`LRUA='P' → BFILIAL='75'`, `LRUA='M' → BFILIAL='76'`, `LRUA='Q' → BFILIAL='77'`.
Se ainda não existe `FTABPR` para aquela tabela+filial+produto, ele é criado por **cópia integral
do registro da mesma tabela com `BFILIAL='00'`** (`_COPYREG`/`_COPYRegHash`), sobrescrevendo
apenas `BFILIAL`, `BUSER := "Sys."` e `BDTULTALT := Date()`. Se o produto for "conjunto"
(`CJ`), a cópia é feita também para cada componente do conjunto, via `ECADSTRU`.
`[Fonte: gertb_mp.prg:274-675]`
**Regra**: o preço de uma "rua" nunca é calculado do zero — é sempre herdado do preço vigente da
tabela geral (filial `00`) da mesma tabela de preço, no momento em que o estoque físico passa a
existir naquela rua.

### 4. Reconciliação tabela 92 → 71/58/FI/PS
Repete, de forma independente de `confmatpr.prg`, a mesma lógica de comparar
`BPRECO1/BPRPROM/BDTIN/BDTEND/BJUR_Q1/BJUR_P1/BPROM_CPG/BPROM_JRS` entre a tabela `92`/`00` e
cada uma das tabelas `71/58/FI/PS`/`00`, copiando o registro inteiro quando há divergência (ou
quando o registro-destino não existe). Diferente de `confmatpr.prg`, aqui **não há chamada a
`rtabelae`** — é apenas uma cópia de campos crus.
`[Fonte: gertb_mp.prg:678-825]`
**[INFERÊNCIA]**: a existência desta segunda cópia da mesma lógica em dois programas batch
diferentes (`confmatpr.prg` e `gertb_mp.prg`) sugere que um dos dois pode ser vestigial/redundante
— ambos rodam a mesma comparação de 8 campos entre `92` e `71/58/FI/PS`, um recalculando margem
via `rtabelae` e o outro não. Antes de portar, confirmar com o time de negócio se os dois jobs
realmente precisam coexistir ou se um substituiu o outro sem que o legado tenha sido removido.

## rot_dir.prg — Rotina diária de nivelamento de garantia/instalação e limpeza

Programa diário (`function main`, protegido por `IsRunning("rot_dir.xhb")`) com **múltiplas
responsabilidades não relacionadas entre si** — típico "job de manutenção geral" que acumulou
tarefas ao longo do tempo:

1. **Casamento de notas de remessa** (`LSTCASAM`/`FRS_REM`/`FRSAID`) — não é regra de preço, fora
   de escopo aqui.
2. **"Igualando Garantias em todas as tabelas com base na tabela 96"** — para cada tabela
   `TNUM` cadastrada em `FCADTAB` com filial `'00'` que **não** esteja na lista `_encarg`
   (tabelas "com encargo") ou seja exatamente `"82"`, o programa varre os produtos de garantia
   da tabela `96` (prefixo em `regua('_garantia')`) e, se o produto de garantia não existir ainda
   naquela tabela `TNUM`, cria o registro por `append automem` (registro em branco) com apenas
   `BNUM`, `BFILIAL='00'`, `BUSER` e `BDTULTALT` preenchidos — **os demais campos de preço ficam
   vazios/zerados**, ou seja, a garantia só fica com "linha existente" na tabela, não com preço
   calculado; presume-se que o preço seja calculado depois por outra rotina (ex.: `rtabelae` via
   tela ou rajada). `[Fonte: rot_dir.prg:72-158]`
3. **"Igualando Instalacoes em todas as tabelas com base na tabela 96"** — mesma lógica do item
   anterior, mas para produtos com prefixo `GI`/`GT` (instalação), sem filtro de `_encarg`.
   `[Fonte: rot_dir.prg:159-196]`
4. Ajustes de tabelas não relacionadas a preço: zera `ficm_exc->EBC` órfão para `100`, limpa
   `verif_ger`, elimina duplicidades em `fcarp_cp` por chave composta
   (`DEMP+DFIL+DPED+DTAB+DFILGQ+DCOD+DQTE+DUNIT`) comparando registro atual com o anterior em
   ordenação — regra de deduplicação puramente técnica, sem relação com preço.
   `[Fonte: rot_dir.prg:197-268]`

**Observação de qualidade**: o comentário no topo do arquivo (`"rotina diaria caso haja
problemas na indexacao voltar de ganbkp"`) sugere que esta rotina é operada manualmente em
cenários de recuperação de desastre/reindexação, não apenas como job agendado normal — relevante
para quem for desenhar o equivalente Java (pode precisar de um modo "reprocessamento manual"
além do agendamento automático). `[Fonte: rot_dir.prg:2]`

---

## O motor central de recálculo: `rtabelaE` (ganlib6.prg:10073-10381)

Toda vez que um preço de `FTABPR` precisa ser recalculado (seja por `confmatpr.prg`, por
`ProcessaRajadaGravarPreco`, ou — fora deste escopo de leitura — pela tela `gan_23f.prg` e por
`revetbe.prg`), o código converge para a função `rtabelaE(nProc, ppll, lAlteraReg, nCustoR, lPAF,
lFromRevTbe)`, que **opera sobre o registro de `FTABPR` atualmente posicionado** (não recebe
chave, é responsabilidade do chamador já ter dado `DbSeek`/`rec_lock`). Ela recalcula, em ordem:

1. **Custo de reposição do produto** — via `RetCustoReposicao`, com fallback/parâmetro
   `nCustoR` opcional; se o cadastro de material (`MAT`) não tem custo válido
   (`mvprep<=0 .and. mrt_ant>0`), copia o custo anterior (`mrt_ant`) para `mvprep`/`mreps`.
2. **Comissão do vendedor (`BCOMISV`/`BCOMIS_E`)** — por família de produto, com valores
   hardcoded no código-fonte (não parametrizados em tabela): garantia/seguro/quebra
   (`_garantia+_seguro+_seg_quebra`) → comissão calculada por `ComisProd()`; NIO/instalação/
   entrega programada (`_nio+_instalacao+_entregaprg`) → comissão fixa **5%** (ou 0% se o
   produto contém `"COMBAT"` no código); "suporte digital" (`regua('_SUPORTEDIG')`) → via
   `ComisProd()`. Mais adiante no mesmo fluxo, para produtos não-serviço: linha `AR`
   (Automação) → comissão fixa **1,5%**; tabelas `68/71/72/73/LC/PS` → **0,5%**; tabelas
   `58/92/FI` → **0,5%** se filial `71`, senão **0%**; tabelas `74`/`AE` → **0,5%**; caso
   contrário, comissão por linha de produto (`EL`/`UT`/`PR` → **1,75%**; `M1` → **2%**; produto
   `S800` → **3%**; default **1%**). Essas regras de comissão **hardcoded por código de tabela**
   são um ponto crítico a extrair para configuração no sistema novo — hoje qualquer nova tabela
   comercial exige alteração deste código-fonte para ter comissão correta.
   `[Fonte: ganlib6.prg:10121-10171, 10254-10269]`
3. **Taxa de juros por faixa de parcelamento (`BJUR_Q1/Q2/P1/P2`)** — regras em cascata:
   tabelas corporativas (`_tabcorp`, exceto `62`) usam 24 parcelas sem juros na 1ª faixa
   (`BJUR_P1=0, BJUR_Q1=24`) e taxa global na 2ª; produtos Apple (`AE`) usam taxa global fixa
   em 10 parcelas; tabelas com "tabela fixa" (`FTABFIX`) usam o número de parcelas sem juros
   cadastrado (`FSEMJRS`); senão, herdam a quantidade de parcelas da condição de pagamento
   (`TCPG_VEN->VQUOT`). A taxa de juros global usada como fallback vem do parâmetro de sistema
   `regua('_taxajuroglobal')`. `[Fonte: ganlib6.prg:10077, 10131-10162, 10190-10243]`
4. **ICMS embutido no preço (`BALIQICM`)** — recalculado via `aicm()`/`abc_icm()` por UF da
   tabela, **zerado** para serviços fora da lista `_srv_automacao`.
   `[Fonte: ganlib6.prg:10107]`
5. **Preço promocional (`BPRPROM`)** — se `IsPromocaoDataFutura()` indica que há promoção
   vigente/futura, recalcula `BPRPROM = ROUND(BPROM_JRS / taxa_promocional, 2)`, onde a taxa é
   obtida via `acha_txpromocional(BPROM_CPG, BNUM)`. `[Fonte: ganlib6.prg:10173-10176, 10224-10253]`
6. **Markups e limites de preço** (`BMARG`, `BMARGL`, `BMKP_GN`, `BMKP_GER`, `BMKP_VEN`,
   `BPRCAL`, `BGNLIM`, `BGERLIM`, `BVENLIM`, `BPRLIM`) — fórmulas encadeadas somando alíquotas
   fiscais + comissões + ganho (`BGN`) + percentuais copiados de `FTABFT` (`BLJP`/`BLJA`/`BADM`)
   sobre o custo de reposição. `[Fonte: ganlib6.prg:10291-10309]`
7. **Preço de etiqueta (`BPRECO1`)** — só é **recalculado a partir da margem** quando: `nProc=2`
   e o preço atual é menor que o preço calculado (`BPRCAL`) em tabela que não é de loja
   (`FCADTAB->TNEG<>'LJ'`); ou `nProc=3` e a diferença entre preço calculado e atual é maior que
   R$1, ou é chamada em modo "ppll" (recálculo em lote), ou o preço está zerado. Nesses casos,
   delega para `GravaNovoPrecoEtiqueta()` (ver seção seguinte). Fora dessas condições, o preço
   de etiqueta manualmente cadastrado é **preservado**, mesmo que a margem tenha mudado — ou
   seja, a regra prioriza não sobrescrever preço digitado manualmente na maioria dos fluxos de
   tela (`nProc=1`). `[Fonte: ganlib6.prg:10310-10326]`
   `BPRECO2`/`BPRECO3` são sempre recalculados como percentuais fixos de `BPRECO1`:
   `BPRECO2 = INT(BPRECO1*.88/.88+.5)` (na prática igual a `BPRECO1` arredondado — possível
   resquício de fórmula antiga com coeficientes diferentes) e
   `BPRECO3 = INT(BPRECO1*.88/.93+.5)`. **[INFERÊNCIA]**: `BPRECO2` com coeficiente
   `.88/.88` é matematicamente uma identidade (`x*.88/.88 = x`), o que sugere um bug histórico
   onde o numerador ou denominador deveria ser outro valor — comparar com
   `fGravaPreco` (`ganlib5.prg:23267`), que usa `int(((pez1*.82)/.88)+.5)` para o campo
   equivalente, com coeficientes diferentes (`.82/.88`). **Vale confirmar com o time de negócio
   antes de portar**, pois pode ser um bug real nunca notado (a diferença fica mascarada porque
   o preço final acaba igual ao de etiqueta). `[Fonte: ganlib6.prg:10319; ganlib5.prg:23267]`
8. **Aprovação automática (`BAPROV`)** — se a margem mínima calculada (`min(margem_com_ou_sem_
   promoção, BMARG)`) é maior ou igual à soma de impostos+comissões+ganho+3 (pontos percentuais
   de "colchão"), o preço é **auto-aprovado** (`BAPROV := "ok"`); caso contrário, em `nProc=1`
   (tela), fica pendente com o nome do usuário logado (`BAPROV := sen_nome`), sinalizando
   aprovação manual pendente. Produtos de serviço são sempre auto-aprovados
   (`BAPROV := "ok"`, linha `ganlib6.prg:10342`). Há também uma lista **hardcoded de usuários**
   (`"MARIE_JULIO_MILTON_MARIO"` / `"MARIE_JULIO_"`) usada para decidir se o campo `BAPROV`
   deve ser limpo/reavaliado quando o processo é chamado por `revetbe.prg` (`nProc=2/3`) —
   nomes próprios de ex-funcionários embutidos na regra de negócio, mesmo padrão de risco já
   identificado em outros módulos do sistema (ver achado equivalente em
   `01a-cliente-fornecedor-credito.md`). **Precisa virar configuração/papel de aprovador no
   sistema novo, não lista de nomes.** `[Fonte: ganlib6.prg:10317-10349, 10321, 10334]`
9. **Trava de piso de preço para filiais 75/76 (`bfilial=='75' .or. '76'`)** — se
   `BPRECO1` for menor que o "preço limite" calculado (`custo * (1 + juros/100)` arredondado
   para cima), o preço, a margem e os limites são forçados para o piso — ou seja, nas sub-tabelas
   "No Estado"/"Mostruário" o preço **nunca pode ficar abaixo do custo ajustado por juros**,
   mesmo que o cálculo de margem normal permitisse. `[Fonte: ganlib6.prg:10355-10365]`
10. Se `BPRECO1` fica negativo ao final do cálculo, o **registro é apagado** (`dbDelete()`) —
    ou seja, preço negativo não é um estado válido persistido, é tratado como remoção da linha
    de preço. `[Fonte: ganlib6.prg:10327-10333]`
11. Se `lPAF` (indicador de uso de equipamento fiscal/PAF-ECF), replica o preço final para a
    tabela auxiliar de PAF via `AtualizaTabPrOra()`. `[Fonte: ganlib6.prg:10377-10379]`

`rtabelaE` é chamada com `rec_lock()` já aplicado pelo próprio chamador em geral, mas ela mesma
também trava (`FTabpr->(rec_lock(.t.))`) e **não desbloqueia o registro ao final** — o comentário
no código (`"Bruno Pereira - 16/10/2019 - RFS 36907 - Projeto Oracle"` sobre as linhas
`//unlock` comentadas, `ganlib6.prg:10371-10376`) confirma que o unlock ficou **intencionalmente
a cargo do chamador**, uma decisão de design frágil (quem esquecer de destravar após chamar
`rtabelaE` deixa o registro travado). `[Fonte: ganlib6.prg:10371-10376]`

### `GravaNovoPrecoEtiqueta()` (ganlib3.prg:58630-58735)
Sub-rotina chamada por `rtabelaE` quando o preço de etiqueta precisa ser recalculado do zero.
Regra especial para **produtos "conjunto" com rateio desativado** (`SUBSTR(BCOD,3,2)='CJ'` e
algum componente do conjunto tem `SRATEIO='N'` em `ECADSTRU`): nesse caso o novo preço de
etiqueta é a **soma do valor à vista de cada componente não rateado** (`ValorAVista()` de cada
`STRU->SPROD`) multiplicada pela quantidade aplicada (`SAPL`), e só sobrescreve `BPRCAL` (preço
calculado) se o novo valor for maior que o atual: `IF BPRCAL < nValoraPrazo`. Para os demais
casos, o novo `BPRECO1` é simplesmente `INT(BPRCAL + .99)` (arredondamento para cima). Em ambos
os casos, `BPRANT` (preço anterior) só é atualizado se já havia uma aprovação (`!EMPTY(BAPROV)`),
preservando o preço anterior "aprovado" como histórico. `[Fonte: ganlib3.prg:58645-58733]`

### `rtabelal()` — validação/expiração de promoção em `FTABLIB` (ganlib5.prg:22298-22456)
Rotina paralela que **não** grava em `FTABPR` diretamente (lê apenas), mas mantém uma tabela
auxiliar `FTABLIB` com a margem calculada de cada promoção ativa (`LATIVO`, `LPROM='P'`). Se a
promoção da tabela mestre (`96`) já venceu (`BDTEND < DATE()`), desativa a entrada em `FTABLIB`
(`LATIVO := "N"`) e propaga a data de fim; senão recalcula a margem promocional
(`LPGER`/`LPVEND`) usando a mesma fórmula de custo+impostos+juros. Existe tratamento duplicado
Oracle-vs-DBF quase idêntico (bloco `If isTableOracle("FTABPR")` replicando a mesma lógica via
SQL) — **candidato a simplificação ao portar**, pois os dois ramos calculam exatamente a mesma
margem, só mudando a fonte dos dados. `[Fonte: ganlib5.prg:22298-22456]`

## `ProcessaRajadaGravarPreco` / `fGravaPreco` — gravação de preço via tela, agendamento e "rajada" em lote (ganlib5.prg:22458-23330)

Comentário do próprio autor no cabeçalho de `fGravaPreco` identifica seu propósito:
`"Objetivo : Gravar alteracao de preco - Tela, Agendamento e Rajada"` (demanda `RFS36806`,
31/05/2019) — ou seja, esta é a **rotina de gravação de preço genérica usada pela tela de
manutenção manual (`gan_23f.prg`), pela funcionalidade de agendamento de preço, e pela
importação em massa ("rajada")**, ao contrário de `confmatpr.prg`/`gertb_mp.prg`, que são jobs
batch autônomos sem interação de usuário. `[Fonte: ganlib5.prg:23161-23164]`

Fluxo de `ProcessaRajadaGravarPreco(cTabela, cPosEstoque, cCodProd, aTabsCopia, hLinha)`:
1. Monta a lista de tabelas a replicar (`c1`) a partir de `aTabsCopia` (ou só `cTabela` se
   vazio); se a tabela `92` está na lista, força a inclusão automática de `FI` e `PS`.
2. Se o registro `FTABPR` (`cTabela+cPosEstoque+cCodProd`) não existe, é um **produto novo
   nesta tabela** (`lNovo := .t.`): cria com `add_rec()` — se isso falhar (registro bloqueado
   por outro usuário), retorna erro com a mensagem literal
   `"Registro FTABPR bloqueado por outro usuario, impossivel atualizar"`
   (constante `PRECO_MSG_ERRO_BLOQUEADO`, `ganlib5.prg:70`) sem interromper o processo — o
   chamador (rotina de rajada/agendamento) decide o que fazer com o erro por item.
   `[Fonte: ganlib5.prg:22521-22611]`
3. Para produto novo, aplica valores-padrão de `BLJP`/`BADD` por tabela (`62`/`66` têm regras
   específicas) e repete as mesmas regras de comissão hardcoded por prefixo/tabela já descritas
   em `rtabelaE`, chamando `rtabelae(1,...)` após cada ajuste de comissão.
4. Aplica dados vindos do "hash de linha" (`hLinha`, presumivelmente uma linha do arquivo de
   rajada ou do agendamento), condicionalmente por campo preenchido:
   - `hLinha["PROMOCAO_CONDICAO_PGTO"/"PROMOCAO_DE"/"PROMOCAO_ATE"/"PROMOCAO_VALOR"]` → grava
     `BPROM_CPG`/`BDTIN`/`BDTEND`/`BPROM_JRS`; se o resultado for inconsistente (`BPROM_JRS=0`,
     `BDTEND` vazio/menor que `BDTIN`/já vencido, ou `BPROM_CPG` vazio), a promoção é **revertida
     por completo** (limpa todos os 4 campos e restaura `BRETER` anterior) em vez de gravar dado
     inválido. `[Fonte: ganlib5.prg:22961-23042]`
   - `hLinha["FIXAR_PRECO_MINIMO"/"FIXAR_GERENTE_ATE"/"FIXAR_CENTRAL"]` → grava
     `BFIX_AV`/`BPRLIM`, força `BFIX_PARC=1` (preço fixo parcelado ativado) e grava também o
     "Valor Mínimo Central" numa tabela auxiliar externa via `GravaValorMinimoCentral()`
     (fora do escopo desta leitura). `[Fonte: ganlib5.prg:23044-23070]`
   - `hLinha["ETIQUETA_CONDICAO_PGTO"/"ETIQUETA_VALOR"]` → sobrescreve diretamente
     `BCPG`/`BPRECO1` **sem** passar por `rtabelae` neste ponto (só entra no recálculo mais
     adiante). `[Fonte: ganlib5.prg:23072-23081]`
   - `hLinha["SUGESTAO_..."]` → grava preço sugerido (`BSUG`/`BSUG_CPG`) e mantém histórico em
     tabela `JTABFOR` (preço sugerido por fornecedor, com ordenação por data decrescente).
   - `hLinha["RETER_VALOR"]` → grava `BRETER` e, se a diferença for relevante (`>0.1`), registra
     um evento de auditoria em `FTABRETER` com timestamp compactado
     (`STR(900000000-VAL(DTOS(...))..., 9)`, um esquema de chave que ordena por data/hora
     decrescente).
5. Ao final, chama `fGravaPreco(.f., lNovo, nCustoR, c1, lServ, nVMC_Preco)`.

`fGravaPreco` então:
- Se algo mudou (`lAlterou`), grava `BUSER := sen_nome` e `BDTULTALT := Date()` no registro
  original. `[Fonte: ganlib5.prg:23182-23188]`
- Se há mais de uma tabela na lista de replicação (`LEN(c1)>3`), **copia o registro inteiro**
  (todos os campos por posição, via array) para cada tabela adicional de `aTabsCopia`, ajustando
  apenas `BNUM`/`BFILIAL`/`BCOD`.
- **Regra de ajuste de preço por UF entre tabelas copiadas**: se a UF de referência da tabela
  destino (`ret_chuftb(cTbl2)`) é **diferente** da UF de origem, o preço de etiqueta é ajustado
  iterativamente (até 3 tentativas) para tentar reconvergir ao preço-alvo original
  (`v_preco`), recalculando margem e custo a cada tentativa e chamando `rtabelae` de novo —
  ou seja, ao replicar preço entre tabelas de estados diferentes, o sistema **não copia o preço
  cru**, tenta preservar o preço de etiqueta original via ajuste de markup (`BADD`), com no
  máximo 3 iterações de convergência antes de aceitar o resultado que sobrar.
  `[Fonte: ganlib5.prg:23236-23270]`
- Repete, mais uma vez, as mesmas regras hardcoded de comissão por tabela/prefixo de produto já
  descritas acima — **a regra de comissão por tabela está duplicada em pelo menos 3 lugares do
  código-fonte** (`rtabelaE`, `ProcessaRajadaGravarPreco`, `fGravaPreco`), sempre com os mesmos
  valores fixos. Ao portar para Java, esta é uma regra clara candidata a virar uma única tabela
  de configuração (tabela × faixa de produto → percentual de comissão) em vez de código
  replicado.

---

## FTABCEL — Por que celular tem tabela de preço separada

`FTABCEL` não é uma variação de canal/filial de `FTABPR` (como `92`/`71`/`58` são) — é uma tabela
**com chave e semântica completamente diferentes**, pensada para o problema específico de venda
de linha móvel: o preço de venda de um aparelho/chip depende não só do produto e da tabela
comercial, mas também da **operadora** e do **plano** contratado (habilitação/portabilidade/
migração), com valores de **rebate financeiro repassado pela operadora** que variam por plano e
têm vigência própria. Nenhum desses três eixos (`COPER` operadora, `CTIP`/`CCODPLA` plano,
`CREBFIN` rebate) existe em `FTABPR`. `[Fonte: imp_celular.prg; gan_23f.prg região 24280-24340
citada no data-model]`

Chave observada em `imp_celular.prg:716`: `DbSeek(cTABELA_VENDA+cCOD_PRODUTO+cOPERADORA+
cCOD_PLANO)` → `CTAB+CCOD+COPER+CTIP` (nota: a coluna do arquivo de importação chamada
`COD_PLANO` é gravada no campo físico `FTABCEL->CTIP`, não em `CCODPLA` — `CCODPLA` tem outro
uso, ver abaixo). Isso é consistente com o índice 1 já documentado no data-model
(`CTAB+CCOD+COPER+CCODPLA` — **correção**: pela leitura do código de gravação, a ordem 1 real
usa `CTIP` como quarto componente de busca, não `CCODPLA`; `CCODPLA` é preenchido só na criação
do registro, ver próximo parágrafo). `[Fonte: imp_celular.prg:601, 716, 720-724]`

**Achado relevante**: `FTABCEL->CCODPLA` **não é o código do plano informado no arquivo** — é
gerado a partir de `pegaid("ftabcel")` (um gerador de sequência/ID interno) truncado para no
máximo 6 dígitos por `aCertCCodPla()` (`ganlib4.prg:44617-44628`, `Substr(cCod,-6,6)` quando o
número tem mais de 6 dígitos). Ou seja, `CCODPLA` é um **identificador técnico interno de
sequência**, não um código de negócio — o nome do campo é enganoso e o comentário do data-model
("código do plano usado no cálculo") está **incorreto**; deve ser corrigido para algo como
"sequência técnica de geração do registro, sem significado de negócio". Isso é relevante para
quem for desenhar a chave primária/técnica da tabela equivalente em Java: não deve ser tratado
como atributo de domínio. `[Fonte: imp_celular.prg:724; ganlib4.prg:44617-44628]`

`FTABCEL` está sempre acompanhada, no mesmo fluxo de negócio, por:
- `FCADCEL` — cadastro do plano em si (operadora+tipo de plano, ativo/inativo, modalidade), com
  chave `EOPER+ETIP`.
- `FOPECEL` — cadastro de operadoras.
- `FCOMCEL` — comissão de habilitação por plano, com vigência (`EATIVO`/`EDTFIM`/`EHORAFIM`).
- `FBVRCEL` — tabela de valores/regras de celular (citada no data-model, não lida neste
  levantamento).
`[Fonte: imp_celular.prg:110, 453; data-model/10-precos-frete-parametros.md]`

## imp_celular.prg — Importação de Arquivos de Planos de Celulares

Programa interativo (menu de duas opções) que processa arquivos-texto recebidos de fora do GAN
(via diretório de rede `/home4/samba/remoto/m1/producao/in/` em produção, ou `.../teste/in/` em
homologação — path hardcoded no código-fonte, **não parametrizado**, o que é um ponto de atenção
para a migração de ambiente/infraestrutura). O nome do sistema fornecedor externo é citado
literalmente no código como **"PriceZ"** (comentários de layout do arquivo e valor fixo gravado
em `FTABCEL->CUSER := "PRICEZ"`), confirmando que os planos e preços de celular são geridos por
um sistema terceiro e importados em lote no GAN, não cadastrados manualmente linha a linha.
`[Fonte: imp_celular.prg:30-34, 113, 456-488, 734]`

### Opção 1 — `Imp_Planos()`: Cadastro de Planos (alimenta `FCADCEL`)

Arquivo texto `cad_plano_celular_*.txt`, campos separados por `;`, layout fixo de 7 colunas:
`OPERADORA(10)`, `COD_PLANO(12)`, `PLANO_ATIVO(1)`, `TIPO_PLANO(1)`, `TECEL(1)`,
`MODALIDADE(1)`, `VALOR_PLANO(10,2)`. `[Fonte: imp_celular.prg:108-118]`

Validações linha a linha, cada uma gerando mensagem de erro **literal** listada abaixo, e
**nenhuma linha é gravada se houver qualquer erro em qualquer linha do arquivo** (validação é
"tudo ou nada" por arquivo, não por linha — `Len(aErros)==0` controla se a gravação acontece):
- Operadora deve existir em `FOPECEL` → `"Operadora nao cadastrada: <valor>"`; ou
  `"Operadora invalida: <valor>"` se excede 10 caracteres.
- Código do plano não pode ser vazio ou exceder 12 caracteres →
  `"Codigo do Plano Invalido: <valor>"`.
- `PLANO_ATIVO` deve ser `"S"` ou `"N"` → `"Plano Ativo Invalido: <valor>"`.
- `TIPO_PLANO` deve ser `"R"` (pré-pago) ou `"O"` (pós-pago) →
  `"Tipo de Plano invalido: <valor>"`.
- `TECEL` deve ser `"S"` ou `"N"` → `"TECEL invalido: <valor>"` (**[INFERÊNCIA]**: TECEL não tem
  significado de negócio identificado no código além do nome — possivelmente "TIM Especial
  Celular" ou indicador de canal técnico; requer confirmação com negócio).
- `MODALIDADE` deve ser um dígito de `"1"` a `"6"` (1-Novo Plano, 2-Portabilidade, 3-Troca,
  4-Adicional Portabilidade, 5-Adicional Troca, 6-Adicional Novo Plano) →
  `"Modalidade invalida: <valor>"`.
- `VALOR_PLANO` deve ser numérico (após troca de `.`/`,` para formato decimal padrão), entre `0`
  e `9999999.99` → `"Valor do Plano invalido: <valor>"`.
`[Fonte: imp_celular.prg:178-236]`

Se a validação global passa, o usuário confirma via `sn("Dados validados. Confirma a importacao
de N registros ?")`. Gravação em `FCADCEL` por chave `EOPER+ETIP` (upsert): se existe, apenas
atualiza; se não existe, cria. Campos gravados: `EATIVO`, `EPREPOS` (tipo pré/pós), `ETECEL`,
`EMODAL`, `EVR_PLANO`; além disso, **zera incondicionalmente** `ECOD:=""`, `EVPC:=0`, `ESEQ:=0`
mesmo em update — indicando que estes 3 campos são de uso exclusivo de outra tela/rotina (não
tocados pela importação de plano em si) e são resetados sempre que o plano é reimportado.
`[Fonte: imp_celular.prg:254-288]`

**Regra de negócio importante**: se `PLANO_ATIVO == "N"` (plano chega desativado no arquivo),
dispara `DesativarPlano()` — ver seção dedicada abaixo — que propaga a desativação para
`FTABCEL` e `FCOMCEL`.

Ao final: renomeia o arquivo de `.proc` para `.ok` (sucesso), `.txt` (se o usuário cancelar a
confirmação, devolvendo o arquivo para reprocessamento) ou `.err` (se houve erro de validação).
Em caso de erro, oferece impressão de relatório de erros. O arquivo é sempre renomeado para
`.proc` **antes** de ser lido, como trava otimista para impedir que dois usuários processem o
mesmo arquivo simultaneamente. `[Fonte: imp_celular.prg:138-141, 292-337]`

### Opção 2 — `Imp_PrecoCelPlanos()`: Preços de Celular x Planos (alimenta `FTABCEL`)

Arquivo texto `precos_celular_*.txt`, layout de 11 colunas documentado **em bloco de comentário
explícito no próprio código-fonte** (raro no sistema — a maioria das outras rotinas não tem essa
documentação inline), mapeando coluna → campo de destino em `FTABCEL`:

| Coluna do arquivo | Tipo/Tam | Campo destino |
|---|---|---|
| TABELA_VENDA | C(2) | `FTABCEL->CTAB` |
| COD_PRODUTO | C(14) | `FTABCEL->CCOD` |
| OPERADORA | C(10) | `FTABCEL->COPER` |
| COD_PLANO | C(12) | `FTABCEL->CTIP` |
| PRECO | N(12,2) | `FTABCEL->CPRECO` |
| DATA_INI | D | `FTABCEL->CDTIN` |
| DATA_FIM | D | `FTABCEL->CDTEND` |
| VALOR_REBATE | N(6,2) | `FTABCEL->CREBFIN` |
| ATIVO | C(1) | `FTABCEL->CATIVO` |
| COND_PAGTO | C(2) | `FTABCEL->CCPG` |
| MODALIDADE | C(1) | `FTABCEL->CMODAL` |

`[Fonte: imp_celular.prg:456-500, comentário literal do código]`

Validações linha a linha, com mensagens literais:
- Tabela de venda deve existir em `FCADTAB` → `"Tabela de Venda nao cadastrada: <valor>"` /
  `"Tabela de Venda invalida: <valor>"` (tamanho).
- Produto deve existir em `MAT`/`ECADMAT` → `"Produto nao cadastrado: <valor>"` /
  `"Codigo de Produto invalido: <valor>"`.
- Operadora deve existir em `FOPECEL` → `"Operadora nao cadastrada: <valor>"` /
  `"Operadora invalida: <valor>"`.
- **Combinação operadora+plano deve já existir em `FCADCEL`** (ou seja, o plano precisa ter sido
  importado antes pela Opção 1 — dependência de ordem entre as duas importações) →
  `"Codigo de Plano nao cadastrado: <valor>"` / `"Codigo de Plano invalido: <valor>"`.
- Preço deve ser numérico, **maior que zero** (não aceita zero, diferente de `VALOR_PLANO` na
  outra importação que aceita zero) e até `999999999.99` → `"Preco invalido: <valor>"`.
- Data de início deve ser uma data válida → `"Vigencia - Data de Inicio invalida: <valor>"`.
- Data de fim deve ser válida e **não pode ser anterior à data de início** →
  `"Vigencia - Data de Termino invalida: <valor>"` /
  `"Vigencia - Data de Termino inferior a Data de Inicio: <valor>"`.
- Valor de rebate deve ser numérico, `>= 0` e até `999999999.99` →
  `"Valor do Rebate invalido: <valor>"`.
- `ATIVO` deve ser `"S"`/`"N"` → `"Preco Ativo Invalido: <valor>"`.
- Condição de pagamento deve existir em `TCPG_VEN` →
  `"Condicao de Pagamento nao cadastrada: <valor>"` / `"Condicao de Pagamento invalida: <valor>"`.
- `MODALIDADE` deve ser dígito `"1"`-`"6"` (mesmo domínio da outra importação) →
  `"Modalidade invalida: <valor>"`.
`[Fonte: imp_celular.prg:563-671]`

Gravação em `FTABCEL` por chave `CTAB+CCOD+COPER+CTIP` (upsert): se existe, atualiza; se não
existe, cria com `CCODPLA := aCertCCodPla(pegaid("ftabcel"))` (sequência técnica, ver achado
acima). Em ambos os casos (novo ou update) são sempre regravados: `CPRECO`, `CDTIN`, `CDTEND`,
`CREBFIN`, `CATIVO`, `CCPG`, `CMODAL`, `CUSER := "PRICEZ"` (fixo), `CDTCAD := DATE()`
(**mesmo em update** — ou seja, `CDTCAD` não representa "data do cadastro original", é
sobrescrita a cada reimportação, o que contradiz a semântica esperada do nome do campo — outro
ponto a corrigir/renomear no modelo novo), e zera `CPRICING`, `CCODREB`, `CCODPLACAL`, `CAVULSO`.
`[Fonte: imp_celular.prg:716-741]`

Mesmo padrão de arquivo `.proc`→`.ok`/`.txt`/`.err` e confirmação via `sn()` da outra importação.

### `DesativarPlano()` (imp_celular.prg:353-425) — desativação em cascata

Chamada quando um plano é reimportado com `PLANO_ATIVO="N"`. Regras:
1. Em `FTABCEL` (ordem 3, `COPER+CTIP`): todo registro de preço ativo (`CATIVO="S"`) para aquela
   operadora+plano é desativado (`CATIVO := "N"`, `CDTEND := DATE()` — fecha a vigência na data
   corrente). Se **nenhum** registro de `FTABCEL` foi encontrado para o plano
   (`lTemCelulares == .F.`), sinaliza que não há mais precificação associada.
2. Em `FCOMCEL` (comissão de habilitação): desativa todos os registros ativos
   (`EATIVO="S" → "N"`, grava `EDTFIM := DATE()`, `EHORAFIM := TIME()`).
3. **Se não havia nenhum preço em `FTABCEL` para o plano** (passo 1 deu `lTemCelulares=.F.`), a
   rotina vai além de desativar: **exclui fisicamente** todos os registros de `FCOMCEL` daquele
   plano com `EATIVO="S"` e **exclui fisicamente o próprio registro de `FCADCEL`** do plano.
   Ou seja, um plano sem histórico de preço associado é considerado "nunca usado" e é limpo do
   cadastro; um plano que já teve preço é apenas desativado (mantendo o histórico em `FTABCEL`
   e `FCOMCEL`). `[Fonte: imp_celular.prg:398-423]`

Esta é uma regra de negócio não-óbvia e importante para a reescrita: **a decisão entre "apagar" e
"apenas desativar" depende de existir ou não histórico de preço vinculado**, não de uma flag
explícita — quem for reimplementar em Java precisa replicar essa checagem de existência antes de
decidir a operação (soft-delete vs. hard-delete).

### Desativação adicional de `FTABCEL` por esgotamento de rebate (ganlib2.prg — `DadosNfCel`)

Fora do arquivo `imp_celular.prg`, mas usando a mesma tabela: `DadosNfCel()`
(`ganlib2.prg:12286-12429`, faturamento de venda de celular) decrementa o saldo de rebate
(`FREBCEL->RQTESALDO`) a cada venda vinculada a um código de rebate (`LCODREB`); quando o saldo
chega a zero, **todos os registros de `FTABCEL` com `CCODREB` igual ao rebate esgotado são
desativados** (`CATIVO := "N"`), em Oracle via `UPDATE ftabcel SET CATIVO='N' WHERE CCODREB=?`,
em DBF varrendo a tabela inteira linha a linha. Ou seja, existe um **segundo gatilho de
desativação de preço de celular**, independente da importação de arquivo: a venda que esgota o
saldo de um rebate desativa automaticamente os preços vinculados àquele rebate.
`[Fonte: ganlib2.prg:12306-12333, 12361-12390]`

---

## Mensagens de erro/alerta literais (consolidado)

| Mensagem | Origem | Contexto |
|---|---|---|
| `Erro ao abrir o arquivo ^ <caminho>` | `imp_celular.prg:129,511` | Arquivo de importação não pôde ser aberto |
| `Layout do arquivo incorreto!` | `imp_celular.prg:148,532` | Número de colunas da 1ª linha do arquivo diverge do layout esperado |
| `Numero de colunas invalido (<N>)` | `imp_celular.prg:164,548` | Linha de dados com número de colunas errado |
| `Operadora nao cadastrada: <valor>` | `imp_celular.prg:183,590` | Operadora não existe em `FOPECEL` |
| `Operadora invalida: <valor>` | `imp_celular.prg:187,594` | Operadora excede o tamanho de coluna |
| `Codigo do Plano Invalido: <valor>` | `imp_celular.prg:194` | Código do plano vazio ou excede tamanho |
| `Plano Ativo Invalido: <valor>` | `imp_celular.prg:201` | Coluna `PLANO_ATIVO` fora de `{S,N}` |
| `Tipo de Plano invalido: <valor>` | `imp_celular.prg:208` | Coluna `TIPO_PLANO` fora de `{R,O}` |
| `TECEL invalido: <valor>` | `imp_celular.prg:215` | Coluna `TECEL` fora de `{S,N}` |
| `Modalidade invalida: <valor>` | `imp_celular.prg:222,669` | Coluna `MODALIDADE` fora de `{1..6}` |
| `Valor do Plano invalido: <valor>` | `imp_celular.prg:232` | `VALOR_PLANO` não numérico ou fora de `[0, 9999999.99]` |
| `Tabela de Venda nao cadastrada: <valor>` | `imp_celular.prg:567` | Tabela não existe em `FCADTAB` |
| `Tabela de Venda invalida: <valor>` | `imp_celular.prg:571` | Tamanho de `TABELA_VENDA` inválido |
| `Produto nao cadastrado: <valor>` | `imp_celular.prg:579` | Produto não existe em `MAT`/`ECADMAT` |
| `Codigo de Produto invalido: <valor>` | `imp_celular.prg:583` | Tamanho de `COD_PRODUTO` inválido |
| `Codigo de Plano nao cadastrado: <valor>` | `imp_celular.prg:602` | Combinação operadora+plano não existe em `FCADCEL` |
| `Codigo de Plano invalido: <valor>` | `imp_celular.prg:606` | Tamanho de `COD_PLANO` inválido |
| `Preco invalido: <valor>` | `imp_celular.prg:615` | `PRECO` não numérico, ou `<=0`, ou `>999999999.99` |
| `Vigencia - Data de Inicio invalida: <valor>` | `imp_celular.prg:623` | `DATA_INI` não é data válida |
| `Vigencia - Data de Termino invalida: <valor>` | `imp_celular.prg:630` | `DATA_FIM` não é data válida |
| `Vigencia - Data de Termino inferior a Data de Inicio: <valor>` | `imp_celular.prg:634` | `DATA_FIM < DATA_INI` |
| `Valor do Rebate invalido: <valor>` | `imp_celular.prg:643` | `VALOR_REBATE` não numérico ou fora de `[0, 999999999.99]` |
| `Preco Ativo Invalido: <valor>` | `imp_celular.prg:651` | `ATIVO` fora de `{S,N}` |
| `Condicao de Pagamento nao cadastrada: <valor>` | `imp_celular.prg:658` | `COND_PAGTO` não existe em `TCPG_VEN` |
| `Condicao de Pagamento invalida: <valor>` | `imp_celular.prg:662` | Tamanho de `COND_PAGTO` inválido |
| `Dados validados. Confirma a importacao de N registros ?` | `imp_celular.prg:252,698` | Confirmação final antes de gravar |
| `Importacao concluida !` | `imp_celular.prg:296,749` | Sucesso |
| `Erro na validacao dos dados` | `imp_celular.prg:306,759` | Aviso de tela quando há erros |
| `Deseja imprimir o relatorio de erros ?` | `imp_celular.prg:317,770` | Oferece impressão do log de erros |
| `Avise o Suporte Tecnico de TI, problemas no custo de reposicao cod:<cod>` | `ganlib6.prg:10099` | `rtabelaE`: produto sem custo de reposição válido em `MAT` |
| `Registro FTABPR bloqueado por outro usuario, impossivel atualizar` | `ganlib5.prg:70,22532,22608` | `ProcessaRajadaGravarPreco`: registro travado por outro usuário durante rajada/agendamento |

---

## Pontos que exigem validação humana antes de reimplementar em Java

1. **Redundância `confmatpr.prg` × `gertb_mp.prg` na reconciliação 92→71/58/FI/PS** — os dois
   programas fazem a mesma comparação de campos entre a tabela 92 e as tabelas 71/58/FI/PS, um
   chamando `rtabelae` e o outro não. Confirmar com negócio/operação se ambos os jobs ainda
   rodam em produção e, se sim, por que motivos divergentes (idempotência, diferentes
   agendamentos) — ou se um é vestigial.
2. **Duplicidade de linha em `CriaReg()` (`gertb_mp.prg:850`)** — a rua `"77"` (Danificado) grava
   `TREFUSO` com sufixo `"DM"` (mesmo sufixo da rua `76`/Mostruário) em vez de um sufixo próprio
   (`"RQ"`, coerente com o `_RQ` usado em `TDESC` na linha anterior). Verificar em produção se
   isso é um bug real (rua Danificado com `TREFUSO` colidindo com Mostruário) antes de portar.
3. **Fórmula de `BPRECO2` em `rtabelaE` (`ganlib6.prg:10319`)** — coeficiente `.88/.88`
   matematicamente neutro, divergente do coeficiente `.82/.88` usado para o campo equivalente em
   `fGravaPreco` (`ganlib5.prg:23267`). Confirmar a fórmula correta com o time de negócio; não
   replicar a fórmula neutra sem confirmação.
4. **Lista de tabelas replicadas hardcoded (`71/58/FI/PS`)** — presente em pelo menos dois
   arquivos-fonte distintos (`confmatpr.prg`/`gertb_mp.prg` e `ganlib5.prg`). Ao reescrever, deve
   virar uma configuração de "tabelas espelho" por tabela-origem, não uma constante replicada em
   múltiplos lugares.
5. **Regras de comissão por tabela/prefixo de produto hardcoded** (percentuais fixos: 1,5% para
   linha `AR`, 0,5% para diversas tabelas, 5% para instalação/NIO, etc.), duplicadas em pelo
   menos três funções (`rtabelaE`, `ProcessaRajadaGravarPreco`, `fGravaPreco`, e ainda a versão
   legada `rtabela` em `ganlib2.prg`). Candidata clara a virar tabela de configuração
   (tabela comercial/faixa de produto → percentual) no sistema novo.
6. **Lista de usuários hardcoded em `BAPROV`** (`"MARIE_JULIO_MILTON_MARIO"`,
   `"MARIE_JULIO_"`) dentro de `rtabelaE` — mesmo padrão de risco de nomes de ex-funcionários
   embutidos em regra de negócio já sinalizado em outros módulos (ver `00-cadastros-indice.md`).
   Deve virar papel/permissão de aprovador, não lista de nomes literais.
7. **`FTABCEL->CDTCAD` sobrescrita em todo update** (`imp_celular.prg:735`) — o nome do campo
   sugere "data de cadastro original", mas o código grava `DATE()` também em atualizações,
   perdendo a data de criação real a cada reimportação. Confirmar se isso é intencional
   (rastrear apenas a última importação) antes de portar a semântica do campo.
8. **Path de importação hardcoded** (`/home4/samba/remoto/m1/producao|teste/in/`,
   `imp_celular.prg:30-34`) — infraestrutura de arquivo compartilhado que precisa de
   equivalente explícito (storage, SFTP, fila) na arquitetura Java; não é um detalhe trivial de
   configuração, é acoplamento direto a um path de rede fixo no código-fonte.
9. **Semântica exata de `TECEL`** em `FCADCEL`/importação de planos — apenas o nome e o domínio
   `S/N` foram confirmados no código; o significado de negócio não está documentado em lugar
   algum do código lido. Precisa de confirmação com o time de negócio de celular.
10. **`rtabelaE` não desbloqueia o registro ao final** (unlock é responsabilidade do chamador,
    intencionalmente) — ao portar para um modelo transacional em Java (ex.: transação JPA/JDBC),
    isso deve virar escopo de transação explícito no chamador, não um lock manual herdado do
    modelo de arquivo DBF/Oracle com `rec_lock`.
