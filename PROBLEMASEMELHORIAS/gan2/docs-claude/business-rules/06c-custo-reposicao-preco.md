# Domínio: Custo de Reposição e Preço de Produto

> Engenharia reversa de regras de negócio (não modelo de dados) a partir do código-fonte xHarbour/Harbour
> do GAN (Fast Shop). Escopo: `rcusto.prg`, `rcusto_simpl.prg`, `rpreco.prg`, `rpreco_simpl.prg`,
> `revetb.prg`, `revetbe.prg`, `ediimp.prg`, `edinfimp.prg`, `in86_gerabase.prg`. Complementado, apenas
> para entender o *consumo* do custo calculado, pela função `RetCustoReposicao()` em `ganlib5.prg:17605`
> (fora do escopo formal, mas é o elo entre "quem calcula o custo" e "quem usa o custo para formar
> preço" — sem ela as regras de `revetb`/`revetbe` não fazem sentido).
>
> Convenção: toda regra cita `arquivo.prg:linha`. Trechos deduzidos sem confirmação literal no código
> estão marcados **[INFERÊNCIA]**. Mensagens de erro/alerta são citadas literalmente entre aspas.
>
> **Achado central do escopo**: dos 9 arquivos pedidos, 2 (`revetbe.prg` e `in86_gerabase.prg`) estão
> **desativados em produção** (o `main()` inteiro é um bloco comentado, precedido de um alerta
> `"ROTINA DESATIVADA"`), e 2 (`ediimp.prg`, `edinfimp.prg`) **não tratam de custo/preço nem de cadastro
> de produto** — tratam de disponibilidade de estoque do fornecedor e de liberação de notas fiscais de
> entrada, respectivamente. Isso é documentado em detalhe abaixo, pois contraria a expectativa inicial
> de escopo.

---

## Visão geral do pipeline (como as peças se encaixam)

O cálculo de custo de reposição e a formação de preço de venda são dois estágios sequenciais e
desacoplados, rodando como jobs em lote (xHarbour compilado, chamado por cron/scheduler — não há
interface de usuário nas rotinas de lote):

1. **Cálculo do custo de reposição** (`rcusto.prg` ou, historicamente, `rpreco.prg` — ver seção sobre a
   relação entre os dois): lê os documentos de entrada de mercadoria (`erent`/`erecomp`, espelhados na
   tabela de trabalho `ec_ere`) dos últimos ~60 dias, pondera preço unitário, frete, ICMS, ICMS-ST, IPI,
   PIS/COFINS e juros de fornecedor ("vendor"), e grava o resultado em três granularidades:
   - `ECREPOS` (por produto, nacional) → replicado para `MAT` (`ECADMAT`) via `UPDATE`/`REPLACE`;
   - `ECREPOSUF` (por produto + UF) → replicado para `ECADREP` (por produto + UF, e por produto + UF +
     filial quando a régua `_FILCUSTOREP_EXC` lista a filial);
   - `ECADREP` é a tabela que as rotinas de preço/venda consultam em tempo real via
     `RetCustoReposicao()`.
   (`rcusto.prg:206-607`, `rcusto.prg:609-1200`, `rpreco.prg:3279-3385`)

2. **Consumo do custo pela formação de preço de venda**: `revetb.prg` (e, quando ativo, `revetbe.prg`)
   varrem a tabela de preço de venda `FTABPR` (uma linha por tabela de preço `FCADTAB.TNUM` + produto) e,
   para cada item, chamam `RetCustoReposicao(cProduto, cFilial, cTipo)` para obter o custo já calculado
   no passo 1, e a partir dele recalculam markup, ICMS, PIS/COFINS, comissão e o preço de venda final
   (`bpreco1` e limites `bgerlim`/`bvenlim`/`bprlim`). (`revetb.prg:107`, `revetb.prg:616-765`)

3. Rotinas de EDI (`ediimp.prg`, `edinfimp.prg`) **não participam deste pipeline de custo/preço** — ver
   seções dedicadas abaixo. A única interseção real é que `ediimp.prg` grava `MAT->MBLOQPE` (bloqueio de
   pedido) a partir do status de disponibilidade informado pelo fornecedor.

---

## Variantes de custo de reposição em `MAT` — significado confirmado

A tabela `data-model/05-catalogo-produtos-cadastros-tecnicos.md` já lista os campos de custo de `MAT`
como `[INFERÊNCIA]` quanto ao significado exato de cada variante. A leitura de `rcusto.prg`,
`rpreco.prg` e principalmente de `RetCustoReposicao()` (`ganlib5.prg:17605-17744`) permite confirmar o
significado com alta confiança:

### "Presente" (nominal) vs. "AVP" (Ajuste a Valor Presente)

No núcleo do cálculo (`rcusto.prg:252-254`, repetido em várias variações ao longo do arquivo):

```
nVl_Cus      := (((ec_ere->reunit*(1-(ec_ere->real_desc/100))+nValFrete) * v6)) / nTxAvp
nVl_Cus_AVP  := (((ec_ere->reunit*(1-(ec_ere->real_desc/100))+nValFrete) * v6)) / nTxOc
```

onde `nTxOc := tx_vrp_cp(nTxMoeda)` é o fator de juros embutido nas condições de pagamento do pedido de
compra (prazo negociado com o fornecedor), e:

```
nTxAvp := if(lTemAvp, nTxOc, 1)     // lTemAvp := "S" $ Regua("_TEMAVP ")
```

(`rcusto.prg:242-246`). Ou seja:

- A variante **AVP** (`nVl_Cus_AVP` → `ECREPOS.RCTMAT_AVP` → `MAT.MVPREP_AVP`) é **sempre** deflacionada
  pelo fator de juros do pedido de compra — remove o custo financeiro embutido no prazo de pagamento
  negociado com o fornecedor, trazendo o valor "a vista"/"à valor presente" **[INFERÊNCIA quanto à
  expansão exata da sigla AVP, não localizada em comentário, mas fortemente sustentada pelo padrão de
  cálculo — divisão pelo fator de juros da OC — e pelo comentário `// Traz a valor presente` em rotina
  irmã `ganlib5.prg:5820`]**.
- A variante **"presente"** (`nVl_Cus` → `ECREPOS.RCTMAT` → `MAT.MVPREP`) só é deflacionada quando a
  régua global `_TEMAVP` está ligada (`"S" $ Regua("_TEMAVP ")`); quando desligada, fica em valor
  **nominal** (valor de face do pedido de compra, sem ajuste financeiro). Isso indica que o sistema está
  em transição para adotar AVP como padrão em todo custo "presente" — controlado por uma única chave de
  régua. Enquanto a régua estiver desligada, `MVPREP` ≠ `MVPREP_AVP` estruturalmente (não apenas por
  arredondamento).

Fonte: `rcusto.prg:14,242-246,252-254,540-554`; `rpreco.prg:` (mesmo padrão, replicado); confirmado pelo
uso consumidor em `ganlib5.prg:17605-17720` (função `RetCustoReposicao`, parâmetro `cTipo`: `"R"` =
reposição/presente, `"A"` = AVP, `"J"` = com juros — comentário literal do autor:
`* cTipo: R=reposicao / J=com juros / A=com AVP` em `ganlib5.prg:17609-17611`).

### "Com juros" (`MREPS` / `RREPJUR`)

`MREPS` não é uma variante de compra separada — é o custo "presente" (`MVPREP`) com um fator de juros
financeiros **interno** (custo de carregar o estoque, baseado nos dias médios de disponibilidade do
produto) aplicado por cima:

```
vii = (f_txjur(txf, if(rdisp<day(date()),rdisp,day(date()))) / 100) + 1
...
repl mreps with mvprep * vii   // rpreco.prg:3364; equivalente em rcusto.prg via ecrepos->rctmat*vii
```

(`rpreco.prg:3290,3364`). `rdisp` é o número médio de dias em estoque desde a entrada, calculado no
mesmo laço de `rcusto.prg` (`vdias`, `rcusto.prg:326,518`). Ou seja: **MREPS = custo de reposição
presente inflado pelos dias de giro do estoque**, usado como base de cálculo de markup em rotinas que
precisam do custo "carregado" (equivalente ao `cTipo="J"` de `RetCustoReposicao`, que devolve
`ECADREP.RREPJUR`/`ECADREP.RCRJUR_BNF`). (`rcusto.prg:2154` função `ccj`, `ganlib5.prg:17605-17719`)

### "Retido" (`MRT_ANT` / `MRT_ATU`) — custo do último documento de entrada, não consolidado

Diferente de `MVPREP` (que é uma **média ponderada de várias entradas recentes**, calculada no laço
principal de `ecrepos`), `MRT_ATU`/`MRT_ANT` são o custo unitário **de um único documento de entrada**
(o mais recente processado no laço de `ec_ere`), sem a ponderação/consolidação multi-nota:

```
vx = ((reunit*reqte)-rec_des+nValIPIAux-(reunit*vicm/100*reqte)+nVl_ICMSST)/reqte
...
update ECADMAT set MRT_ANT = MRT_ATU, MRT_ATU = vx, ...
```

(`rpreco.prg:3333,3339-3340,3364`). A cada execução, o valor "atual" (`MRT_ATU`) envelhece para
"anterior" (`MRT_ANT`), e um novo "atual" é calculado a partir da nota mais recente — um histórico de
profundidade 1 (apenas a leitura anterior é preservada, não uma série).

**Regra de fallback crítica** (achada em dois lugares independentes, o que reforça a confiança): quando
o custo consolidado "presente" vem zerado ou inválido (`<= 1`), o sistema **copia o custo retido
anterior para dentro do custo presente**, e move o valor antigo de presente para `MREPS`:

```
if (mat->mvprep <= 1 .OR. mat->mcr_bnf <= 1) .and. mat->mrt_ant#1 .and. mat->mrt_ant>0
   repl mat->mvprep with mat->mrt_ant, mat->mcr_bnf with mat->mrt_ant,
        mat->mreps  with mat->mvprep (valor antigo), mat->mcrjur_bnf with mat->mvprep (valor antigo),
        mat->muser  with "Calculado"
```
(`rpreco.prg:1296-1317`). A mesma regra, versão mais simples, existe em `revetb.prg` dentro de
`rtabela_rev()`: `if !eof() .and. mvprep<=0 .and. mrt_ant>0 .and. rec_lock() then repl mvprep with
mrt_ant, mreps with mvprep` (`revetb.prg:621-624`), e ao contrário, se `MAT` não é encontrado, a linha de
preço em `FTABPR` é **excluída** com log `"REVETB(3)"` (`revetb.prg:625-632`). **[INFERÊNCIA quanto ao
propósito de negócio]**: `MRT_ANT`/`MRT_ATU` funcionam como uma rede de segurança contra falha do
cálculo consolidado (produto sem entradas recentes suficientes para o laço de `ecrepos`, ou erro de
cálculo que zera o resultado) — sem essa rede, o produto ficaria sem custo válido e sua linha de preço
seria apagada.

### "Bônus" / "bonificado" (`MCR_BNF`, `MCRJUR_BNF`, `MCRAVP_BNF`)

Não é bonificação comercial (desconto/brinde) — é uma variante fiscal usada por uma distribuição
específica com regime de ICMS diferenciado (a régua `_CDPB`, um Centro de Distribuição com benefício
fiscal — pelo padrão de uso e comentários "CDPB Fase II", plausivelmente Paraíba). O ponto de decisão
está inteiramente em `RetCustoReposicao()`:

```
lCDPB_BNF := .T.   // (comentado o trecho que restringia por produto/UF — ver observação abaixo)
IF lCDPB_BNF
   IF cTipo = "R"  THEN nCusto := ecadrep->rcr_bnf
   ELSEIF cTipo = "A" THEN nCusto := ecadrep->rcravp_bnf
   ELSEIF cTipo = "J" THEN nCusto := ecadrep->rcrjur_bnf
ELSE
   if cTipo = "R"  THEN nCusto := ecadrep->rrep
   elseif cTipo = "A" THEN nCusto := ecadrep->rrep_avp
   elseif cTipo = "J" THEN nCusto := ecadrep->rrepjur
ENDIF
```
(`ganlib5.prg:17657,17704-17720`). Ou seja: **para cada tipo de custo pedido ("R"/"A"/"J"), existe um par
de campos — o normal e o "_BNF"** — e `RetCustoReposicao()` escolhe qual par usar. No trecho lido, o
bloco de código que originalmente restringia `lCDPB_BNF` a produtos/UFs específicos via
`PermiteAbastCDUF(...)` está **inteiramente comentado** (`ganlib5.prg:17658-17669`, todas as linhas
prefixadas `// WDB CD ES ATADADISTA //`), e a linha ativa logo acima fixa `lCDPB_BNF := .T.`
incondicionalmente (`ganlib5.prg:17657`). **Isso significa que, no código lido, a variante "bonificada"
é usada sempre, para todo produto/filial/UF — precisa de validação humana** (ver seção final) para
confirmar se essa é realmente a intenção atual ou um remanescente de uma refatoração (comentário do
próprio código sugere que a restrição por UF/CD foi desativada deliberadamente durante o projeto "CD ES
Atacadista", mas não há explicação de por que o `.T.` incondicional ficou).

O cálculo em si, no motor de custo, é idêntico ao da variante normal, mas usando alíquotas de ICMS/ST
diferentes quando a filial de entrada está na lista da régua `_CDPB`:
```
nVl_Cus_C_ICMS_BNF := nVl_Cus_C_ICMS_BNF + nVl_Cus + nVl_ICMSST_PB
...
IF !(ec_ere->refil $ cCDPB)
   nAl_ICMS_PB := 0
ENDIF
```
(`rcusto.prg:275-281,295-296`) — ou seja, quando a filial de entrada **não** está na lista de filiais do
CDPB (`_CDPB`), a alíquota de ICMS usada na variante "PB"/bonificada é zerada (`nAl_ICMS_PB := 0`),
fazendo `MCR_BNF` ficar sistematicamente mais alto que `MVPREP` normal fora do CDPB (porque não desconta
o crédito de ICMS que a variante normal desconta). Dentro do CDPB, a variante bonificada usa
`vr_cargali`/regras de "carga líquida" específicas (`rcusto.prg:260-262`).

### Kit/conjunto (`MTIP="A"`) — custo é soma ponderada dos componentes

Quando o produto é um conjunto (`MAT.MTIP == "A"`), nenhuma das variantes acima vem de compra direta —
o custo é a soma dos custos dos componentes (`ECADSTRU`/`stru`, campo `SAPL` = quantidade aplicada de
cada componente no kit), para todas as variantes simultaneamente:

```
function ccj(pjvx, pjflag, lMdmAtivo)   // "posicionado em ecadmat e tipo == A"
   ... percorre stru (estrutura do conjunto) ...
   nmvprep      += round(mvprep      * stru->sapl, 2)
   nmvprep_avp  += round(mvprep_avp  * stru->sapl, 2)
   nmreps       += round(mreps       * stru->sapl, 2)
   nmcr_bnf     += round(mat->mcr_bnf    * stru->sapl, 2)
   nmcravp_bnf  += round(mat->mcravp_bnf * stru->sapl, 2)
   nmcrjur_bnf  += round(mat->mcrjur_bnf * stru->sapl, 2)
   pjv6         += round(mrt_ant * stru->sapl, 2)     // soma também "retido"
   ...
   update ECADMAT set MVPREP=nmvprep, MVPREP_AVP=nmvprep_avp, MREPS=nmreps,
                       MCR_BNF=nmcr_bnf, MCRAVP_BNF=nmcravp_bnf, MCRJUR_BNF=nmcrjur_bnf,
                       MRT_ANT=pjv6, MTABFOR=pjv7, MTF_ANT=pjv8,
                       MICM=(pjv9/mrt_ant)*100, MIPI=(pjva/mrt_ant)*100, ...
```
(`rpreco.prg:4180-4267`, idêntico em `rcusto.prg:2154-2279`). Também recalcula `MICM`/`MIPI` do conjunto
como média ponderada das alíquotas dos componentes, e propaga um percentual especial de ICMS para
`FICM_EXC` quando algum componente tem `ficm_exc->eportaria` preenchido (`rpreco.prg:4270-4304`). Linhas
de `ECADSTRU` com `SAPL<=0` são **excluídas** do cadastro (exceto quando `lMdmAtivo` — MDM ativo — está
ligado, caso em que a limpeza automática de estrutura é desativada) (`rpreco.prg:4204-4207,4190-4197`).

Além disso, quando `RetCustoReposicao()` não encontra custo cadastrado para um conjunto (`nCusto < 1` e
`SubStr(cProduto,3,2)=="CJ"`), ele chama `CalcVlCustoCJ()` sob demanda para os três tipos (`R`, `A`, `J`)
e **grava o resultado de volta em `ECADREP`** como efeito colateral de uma simples consulta de preço
(`ganlib5.prg:17723-17744`) — **[INFERÊNCIA]**: isso funciona como um cache preenchido lazily (só
calcula o custo do conjunto quando alguém pede o preço, não no job em lote).

---

## `rcusto.prg` — motor de cálculo do custo de reposição (lote, produção)

Função única (`FUNCTION Main()`, `rcusto.prg:6`), sem parâmetros, roda como job agendado. Estrutura em
quatro passes sequenciais sobre os documentos de entrada consolidados em `ec_ere` (cópia local de
`ERENT`/`ERECOMP`, atualizada antes de cada rodada — ver nota de performance abaixo):

1. **Passe nacional por produto** (`rcusto.prg:206-607`): agrupa por `ECREPOS.RCOD` (SKU), soma as
   últimas entradas até saturar a quantidade em uso (`ecrepos->rqtef+rqtet`), pondera custo
   presente/AVP/bonificado/bonificado-AVP, e grava em `ECREPOS.RCTMAT` / `RCTMAT_AVP` / `RCR_BNF` /
   `RCRAVP_BNF`, junto com `RIPI`, `RICM`, `RDISP` (dias médios), `RPIS`, `RCONFINS` — os dois últimos
   com **piso e teto hardcoded**: PIS entre 0,2% e 1,65%; COFINS entre 0,2% (0% no passe por UF) e 7,6%
   (`rcusto.prg:520-523,1109-1112`). Produtos sem nenhuma entrada localizada em `ec_ere` são **excluídos
   de `ECREPOS`** (`dele && elimina o item por nao existir entradas`, `rcusto.prg:590`).
2. **Passe por UF** (`rcusto.prg:609-1200`): mesma lógica, mas agrupando por `ECREPOSUF.RUCOD+RUF` (e
   também por filial quando a filial está na régua `_FILCUSTOREP_EXC` — "custo por filial",
   `rcusto.prg:622,637-646`), com tratamento especial para entradas na UF "PB" que não vieram do CDPB
   (bloco extenso `IF ec_ere->REUF="PB" .AND. !ec_ere->refil $ cCDPB`, `rcusto.prg:667-850`) — esse bloco
   recalcula o custo a partir de uma tabela auxiliar `FRSCOMP` (custo médio móvel/último custo do CD de
   origem) quando a entrada é uma transferência (`RETIP $ cTransf`, onde `cTransf = "_ZT_TE_EQ_QT_"`,
   `rcusto.prg:43`), em vez de recalcular do zero a partir do documento fiscal.
3. **Consolidação em `MAT`/`ECADMAT` e em `ECADREP`** (linhas equivalentes às de `rpreco.prg:3279-3460`,
   documentadas na seção acima) — replicada função a função entre os dois arquivos.
4. **Casos sem nenhuma entrada em nenhum estado** — função `CustoParaEstadosSemEntradas()`
   (`rcusto.prg:2280`), chamada a partir do passe por UF: quando um produto tem custo em `ECADREP` para
   outra UF mas nenhuma entrada na UF pedida, copia o custo de `ECADREP` (registro existente, sem UF
   filtrada) para o registro daquela UF (`rcusto.prg:2280-2350` aprox., mesmo corpo em
   `rpreco.prg:4312-4397`).

**Guarda de execução**: a rotina não roda aos domingos **se a régua `_RCUSTO_DOMINGO` estiver
= "SIM"** (não é incondicional): `if lProducao .and. Regua("_RCUSTO_DOMINGO", .f.) == "SIM" then
MsgRotinas("Esta rotina nao roda aos domingos") ... GravaJob(...) ... quit` (`rcusto.prg:120-125`).
Também não roda se já houver uma instância em execução: `IsRunning("rcusto.xhb", .t.) <= 200`
(comparação de PID/lock — se retornar `<= 200`, assume-se que não há instância ativa) (`rcusto.prg:116`).

**Nota de performance/operacional**: antes de processar, em produção, a rotina copia a tabela `ec_ere`
gerada por outro processo (`rcusto/ec_ere`) para o lugar da tabela em uso, faz backup da antiga em
`rcusto/old/ec_ere`, e grava um marcador de data em `GANREGUA` (`_RPRECO_EC_ERE`) para **não repetir a
cópia se a rotina rodar duas vezes no mesmo dia** — comentário do autor: `// Para nao causar
indisponibilidade - mauroms - Inicio` (`rcusto.prg:152-192`) — indica que a cópia direta já causou
indisponibilidade em produção no passado.

Ao final, dispara e-mail com o histórico de preços de servidor "TABELA PRECO - recalculo" quando algum
preço de venda calculado (`ecrepos->mvprep`) muda de forma perceptível (usado por `revetbe.prg`, não por
`rcusto.prg` diretamente — ver seção de `revetbe`).

---

## `rcusto_simpl.prg` — mesma engine, modo interativo de homologação (um produto por vez)

**Não é uma rotina de negócio paralela** — é a **mesma lógica de `rcusto.prg`, byte a byte** (confirmado
por diff estrutural: as duas funções `ccj()` e `CustoParaEstadosSemEntradas()` são idênticas, e o corpo
principal difere apenas em wrapper). As diferenças são todas de operação, não de regra de negócio:

- É uma tela interativa (`@ ... say ... get cCodProd ... valid viewseek(...)`), que pede um único
  produto ao usuário antes de calcular (`rcusto_simpl.prg:136-144`), em vez de varrer toda a base.
- Os laços de `ECREPOS`/`ECREPOSUF`/`MAT` são restritos ao produto informado (`SEEK cCodProd ... WHILE
  ... rcod = cCodProd`, `rcusto_simpl.prg:193-195,599-601`, etc.), em vez de `DbGoTop()`/varredura
  completa.
- Mensagem de bloqueio de domingo é diferente ("Esta rotina nao roda de sabado para domingo" em vez de
  "Esta rotina nao roda aos domingos") mas a régua de controle é a mesma (`_RCUSTO_DOMINGO`)
  (`rcusto_simpl.prg:128`).
- Usa a mesma tabela `ec_ere` de produção diretamente (sem a cópia com backup descrita acima) —
  `rcusto_simpl.prg:167-177` abre `xhbdefault()+"ec_ere"` direto, sem a etapa de "não causar
  indisponibilidade".

**Uso pretendido**: ferramenta de diagnóstico/homologação para recalcular e inspecionar o custo de um
único SKU sem rodar o job completo — não deve ser invocada como parte do fluxo automático de produção.
Diferente de `rpreco_simpl.prg` (ver abaixo), **não há guarda explícita que impeça a execução em
produção** — é uma diferença notável entre os dois pares simpl/batch e vale checar com o time se
`rcusto_simpl` está de fato restrito a homologação apenas por convenção operacional.

---

## `rpreco.prg` — motor legado/paralelo de custo de reposição, com tarefas de manutenção adicionais

`Function Main(wvez)` (`rpreco.prg:33`). **Acredita-se, com alta confiança, tratar-se de uma versão mais
antiga/irmã de `rcusto.prg`, ainda mantida em produção**: os blocos de cálculo de custo (ponderação de
`ec_ere`, gravação em `ECREPOS`/`ECREPOSUF`/`ECADREP`/`MAT`, função `ccj()`, função
`CustoParaEstadosSemEntradas()`) são **idênticos linha a linha** aos de `rcusto.prg` (mesmas fórmulas,
mesmos nomes de variável `nVl_Cus_C_ICMS`, `vii`, `vx`, `vy`, mesma sequência de `REPLACE`). Não há, no
código lido, nenhuma chamada de um arquivo ao outro nem comentário explicando a relação — **é preciso
confirmar com o time de operações se ambos os jobs (`rcusto` e `rpreco`) estão de fato agendados e ativos
simultaneamente, ou se `rpreco.prg` está em processo de substituição por `rcusto.prg` e mantido apenas
como contingência** (ver seção de validação humana).

Apesar do nome ("**r**ecálculo de **preco**"), a rotina **não recalcula preço de venda** — `FTABPR` é
apenas aberta (`rpreco.prg:800`) mas nunca gravada; toda a lógica é sobre custo de reposição em `MAT`.
O nome é histórico/impreciso a partir da leitura do código.

Diferenças de `rcusto.prg` (além da robustez adicional de migração Oracle, presente em ambos em graus
variados):

1. **Guarda de execução mais rígida**: nunca roda aos domingos, **sem depender de régua**
   (`if dow(date())==1 .and. AreaSistema("producao") then GravaJob(...) quit`, `rpreco.prg:192-197`) —
   ao contrário de `rcusto.prg`, cujo bloqueio de domingo é condicionado à régua `_RCUSTO_DOMINGO`.
2. **Reconstrói o histórico de entradas diretamente de `erent`/`erecomp` via SQL** (com `JOIN` para
   `scadger`), corrigindo divergências de cidade do fornecedor (`TCID`) antes de calcular
   (`rpreco.prg:314-338`) — não usa a cópia pré-processada `ec_ere` da mesma forma "protegida contra
   indisponibilidade" que `rcusto.prg` usa.
3. **Gestão do flag `MAT->M_OLD`** ("produto antigo/substituído", conforme `data-model/05...md`):
   percorre todo o cadastro de produtos e desliga `M_OLD` se houve compra nos últimos 40 dias ou venda
   nos últimos 30 dias (`rpreco.prg:593-601`), ou liga `M_OLD` se não há compra há mais de 60 dias **e**
   não há estoque físico nem movimento (`ESTOQ`/`EMOVIMTO`) para o SKU (`rpreco.prg:631-693`). Essa
   lógica **não existe em `rcusto.prg`**.
4. **Alerta de divergência de IPI pela última compra** — bloco dedicado (`rpreco.prg:1240-1342`,
   título do e-mail `"ALT.DE IPI PELA ULTIMA COMPRA"`, `rpreco.prg:34`): compara `MAT->MIPI` com a
   alíquota de IPI observada na entrada mais recente do produto; se diferente, **atualiza
   `MAT->MIPI` automaticamente** e registra a mudança numa lista para e-mail, exceto quando a alíquota
   nova é zero e o fabricante não é `"MS"` — nesse caso a mudança **não é aplicada** e é registrada como
   suspeita: `aadd(aMensagem, padr(...)+" IPI Ant: "+...+" NAO foi Alt.p/ "+...+" verifique")`
   (`rpreco.prg:1292-1294`). O relatório é enviado por `ger_mail()` (rede interna) e/ou `EnviarEmail()`
   (`rpreco.prg:1330-1341`). **Também não existe em `rcusto.prg`.**
5. **Sanitização de `ECREPOS`/`ECREPOSUF`** antes de calcular: remove linhas de serviço indevidas e força
   `rqtef=1, rqtet=-1, rven=0` em todas as linhas restantes (`rpreco.prg:718-796`) — um reset de
   contadores de quantidade que não aparece em `rcusto.prg`.

**Consequência para a reescrita**: como as fórmulas de custo são idênticas, a implementação Java deve
tratar o "cálculo do custo de reposição" como **uma única função pura**, e as diferenças de `rcusto` vs.
`rpreco` (guarda de domingo, gestão de `M_OLD`, alerta de IPI, sanitização de contadores) como
**tarefas de manutenção agendadas separadamente** — decisão de produto pendente sobre quais delas
seguem sendo necessárias (`M_OLD` e o alerta de IPI parecem regras de negócio vivas; a sanitização de
`rqtef/rqtet/rven` parece um artefato do modelo de dados legado, possivelmente descartável num redesenho
de schema).

---

## `rpreco_simpl.prg` — variante de homologação, **bloqueada explicitamente em produção**

Mesma relação de `rcusto_simpl.prg` para `rcusto.prg`: é a mesma engine de `rpreco.prg`, com uma tela
interativa (`@ ... get cCodProd ...`) restringindo o cálculo a um único produto informado pelo usuário.

Diferença de segurança importante em relação a `rcusto_simpl.prg`: **esta rotina se recusa a rodar em
produção**, avisando um e-mail fixo e abortando:

```
STATIC aTI := "wlbastos@br.ibm.com"
cAssunto := "rpreco_simpl.prg em producao: LOGIN=...,LOGNAME=...,USER=..."
...
IF AreaSistema("producao")
   EnviarEmail(,,"fastsac@fastshop.com.br",aTI,,,,cAssunto,{},...)
   ALERT("ESSA ROTINA NAO PODE SER EXECUTADA EM PRODUCAO")
   QUIT
ENDIF
```
(`rpreco_simpl.prg:29-33,196-201`). Mensagem literal exibida ao usuário:
**"ESSA ROTINA NAO PODE SER EXECUTADA EM PRODUCAO"**. Isso reforça a hipótese de que os pares
`*_simpl.prg` são ferramentas de bancada de homologação, não rotinas de produção — mas evidencia também
uma inconsistência: `rcusto_simpl.prg` **não tem o mesmo guarda**, o que é um risco operacional a
verificar (ver seção final).

---

## Consumo do custo: `RetCustoReposicao()` (`ganlib5.prg:17605`) — fora do escopo formal, mas essencial

Documentada em detalhe na seção de variantes acima. Pontos adicionais relevantes para quem for
reimplementar a formação de preço:

- Assinatura: `RetCustoReposicao(cProduto, cFilial, cTipo, lOrig, cUF)`. Comentário do autor no topo da
  função explica a intenção original: *"Funcao para retornar o custo de reposicao referente ao estado da
  filial. Caso nao encontre para o estado informado, retornar o custo de reposicao de SP."*
  (`ganlib5.prg:17606-17608`) — fallback documentado para São Paulo quando a UF não tem custo próprio
  (mecanismo adicional ao `CustoParaEstadosSemEntradas()` do passo de cálculo).
- Validação de parâmetro com erro literal: se `cTipo` não é `"R"`, `"J"` nem `"A"` (após a régua
  `_RCUSTO_AVP` forçar `"A"` sempre que `cTipo<>"J"` e a régua estiver ligada —
  `ganlib5.prg:17647-17648`), a função aborta com
  **`alert("Erro na chamada da funcao retCustoReposicao. Parametro cTipo invalido.")`**
  (`ganlib5.prg:17649-17651`).
- Regra de UF: se `cFilial` vazio e `cUF` informado, usa `cUF` diretamente; senão resolve a UF a partir
  da filial via `ret_chuf(cFilial)`; se nada resolver, usa `"SP"` como padrão hardcoded
  (`ganlib5.prg:17639-17656`).
- Para conjuntos sem custo cadastrado, delega a `CalcVlCustoCJ()` e **grava o resultado de volta**
  em `ECADREP` como efeito colateral (comportamento "calcula sob demanda e cacheia") —
  `ganlib5.prg:17723-17744`.

---

## `revetb.prg` — recálculo da tabela de preço de venda (`FTABPR`)

"REVETB" = **RE**visão de **TAB**ela (a régua/comentário do próprio arquivo confirma o domínio: opera
inteiramente sobre `FTABPR`/`FCADTAB`, a tabela de preço de venda — "ETB" não é "estrutura tabela"
como hipotetizado no enunciado da tarefa, é a abreviação do nome do arquivo/programa em si, sem
significado próprio adicional — **[INFERÊNCIA]**, não há comentário que expanda a sigla).

`function main(lOpt)` (`revetb.prg:4`). Fluxo:

1. **Guarda de execução**: só roda se não houver instância ativa (`IsRunning("revetb.xhb", .t.) <= 200`,
   `revetb.prg:8`) — comentário de código: `// 21/03/2012 - Subir preco a vista` (indica que a rotina
   nasceu/foi retrabalhada para um projeto específico de "subir preço à vista", e boa parte do código
   tem comentários `rec_lock`/`unlock` comentados com essa mesma marca, sinalizando uma reescrita que
   consolidou vários `rec_lock()` num só por tabela, por performance).
2. **Filtra tabelas de preço elegíveis** (`FCADTAB` × `FTABPR`): pula tabelas cujo número está na régua
   `_encarg` (tabelas com encargos financeiros) a menos que também estejam em `_tabcorp` (tabelas
   corporativas) — ou pula quando a tabela está inativa (`TTABATIVA == "I"`) ou já revisada hoje
   (`REVETB == Date()`) (`revetb.prg:69-84`). Quando uma tabela está inativa, ela é marcada como revisada
   hoje mesmo sem processar (`REVETB := Date()`, `TBINI`/`TBFIM := TIME()`) — parece existir só para
   "consumir" o ciclo de revisão sem reprocessar preços de tabelas desligadas.
3. **Remove itens de "mostruário" legado**: linhas de `FTABPR` cuja descrição termina em `"_M_"` são
   deletadas com log `"...REVETB(1)"` (`revetb.prg:85-91`).
4. **Para cada item de preço não-serviço**, chama `retcustoreposicao(bcod, _filtb)` e recalcula, via
   função local `rtabela_rev()`, uma cascata de campos de `FTABPR`: markup bruto (`bgn`), taxas
   financeiras por prazo de pagamento (`acha_dm`/`acha_tx`), redução de ICMS por UF (`aicm`/`abc_icm`),
   PIS/COFINS (`apis`/`CorrigePisCofinsFTABPR`), e o preço final:
   ```
   pp   = bcomisr+bcomisv+bgn+bljp+blja+badm+bconfins+bpis+red_icm+badd
   pp1  = _custo/(1-(pp/100))
   ppz1 = int((_custo/(1-((pp+pptx)/100)))+.5)
   repl bpreco1 with pez1, bprcal with ppz1, bpreco2 with int(((pez1*.82)/.88)+.5),
        bpreco3 with int(((pez1*.82)/.93)+.5), bjur with pptx, bmarg with pptx+pp, ...
   ```
   (`revetb.prg:666-687`). `bpreco2`/`bpreco3` são derivados de `bpreco1` por fatores fixos
   `.82/.88` e `.82/.93` — **[INFERÊNCIA]**: provavelmente preços para modalidades de pagamento
   diferentes (ex.: 2 e 3 parcelas, ou canais diferentes) — não há comentário confirmando a semântica
   exata; recomenda-se validar com o time de precificação antes de portar.
5. **Regras de comissão hardcoded por tabela/linha** (não parametrizadas em tabela de configuração — são
   `if/elseif` literais no código): comissão 1,5% para linha `"AR"` (exceto tabela `"LC"`); 0,5% para
   tabelas `"68"`,`"71"`,`"72"`,`"73"`,`"LC"`,`"PS"`; comissão zerada (ou 0,5% na filial `"71"`) para
   tabelas `"58"`,`"92"`,`"FI"`; 0,5% para tabelas `"74"`/`"AE"`; senão, comissão por tipo de produto
   (`3%` para `MPROD=="S800"`, `1,75%` para linhas `"EL"/"UT"/"PR"`, `1%` caso contrário)
   (`revetb.prg:119-143,405-430`, repetido 3× no arquivo para os diferentes modos Oracle/DBF). O
   comentário do próprio autor sinaliza incerteza/dívida técnica nessas regras: `// culik nok cade o AE?
   // mauroms ajustado` (`revetb.prg:132,420`) e `// psdjenir // culik ok` (`revetb.prg:124`) — nomes
   de desenvolvedores validando ajustes um do outro, sinal de regra historicamente frágil/discutida.
6. **Exclusão por limites inválidos**: se `bgerlim<=0` ou `bvenlim<=0` após o recálculo, a linha de preço
   é **excluída** de `FTABPR` (não apenas marcada), com `buser := "DEL:revetb"` e log
   `"...REVETB(2)"` (`revetb.prg:196-203`).
7. **Aprovação (`baprov`) é automática, não é alçada humana**: o campo é preenchido com a string
   `"AUTOMATICO"` sempre que fica vazio (`revetb.prg:191-195,759-763`), com `"ok_cf.M"` quando o preço
   promocional é recalculado (`revetb.prg:158-160`), com `"gan"` quando a margem líquida bate exatamente
   com o piso calculado (`bmargl==ppz3`, `rtabela_rev()` interno, `revetb.prg:704-709`), e com `"ok"`
   para as filiais/tabela `"75"`/`"76"` quando vazio (`revetb.prg:735-738`). **Nenhuma trava de alçada
   humana (aprovação manual por valor/percentual) foi encontrada nos arquivos lidos** — `baprov` é uma
   tag de auditoria automática, não um gate de aprovação. Se existir aprovação manual de preço em algum
   outro ponto do sistema GAN, ela está fora do escopo desta leitura — **precisa confirmação com o time
   de negócio antes de assumir que a formação de preço é 100% automática**.
8. **Piso absoluto pelo custo**: se `bgerlim<_custo`, força `bgerlim := int(_custo+.9)` — o preço "gerência"
   nunca pode ficar abaixo do custo (arredondado para cima) (`revetb.prg:754-757`).
9. Ao final, agenda o próximo ciclo (`GravaJob("revetb")`), mas o job **só executa a segunda metade do
   processamento (loop de "verifica se prod#mprod e recalcula tudo de novo") se for quinta-feira ou dia
   fixo `01/02/04`** — `if dow(date())#5 .and. date()#ctod("01/02/04") then GravaJob(...) quit`
   (`revetb.prg:371-375`) — ou seja, a maior parte da manutenção mais pesada de `FTABPR` (segunda
   metade do arquivo, linhas 376-604) só roda uma vez por semana.

---

## `revetbe.prg` — variante por filial/UF de `revetb` — **DESATIVADA**

`Function Main(pReprocessa)` (`revetbe.prg:7`). A primeira linha executável do corpo é:

```
Aviso("ROTINA DESATIVADA")
```
(`revetbe.prg:12`), seguida de comentário do autor explicando o motivo:
*"RFS36907 SP08 - Migracao Oracle (ECADSTRU) - Eduardo Saragiotto - 2020-03-13 17:26:15. Em acordo com
Medeiros, Mauro e Danilo."* (`revetbe.prg:9-10`). **Todo o restante do corpo da função (linhas 14-1127,
mais de 1100 linhas) está dentro de um bloco de comentário `/* ... */` e nunca executa.**

Pelo código morto ainda legível dentro do comentário, dá para reconstruir a intenção original (útil como
referência histórica, mas **não deve ser portado como regra viva sem confirmação**): era a versão de
`revetb` com granularidade por **filial** (`fcadtab->TFEINI`/`TBEFIM`/campo `REVETBE`, paralelo a
`REVETB`), processando `FTABPR` filial a filial dentro de cada tabela de preço, com a mesma cascata de
cálculo de comissão/markup, mas incluindo um bloco adicional de cálculo de preço "sugerido" do fornecedor
(`bsug`, `bsug_cpg`, `bsug_jrs`, a partir de `jtabfor`/`jcomp`/`ecpg_cp`) e um ajuste iterativo de até 10
tentativas para forçar `bpreco1 >= bprcal` reduzindo `badd` (bloco `for zz=1 to 10 ... rtabelae(2,...) ...
next`, `revetbe.prg:549-571`). Também tinha uma regra especial fixa para a tabela `"66"` às sextas-feiras
(`dow(date())=5`), zerando várias taxas e fixando `bpreco1 := 1` (`revetbe.prg:264-287`) — provavelmente
uma tabela promocional/de brinde. **Como a rotina está desativada, nenhuma dessas regras deve ser
reimplementada sem antes confirmar com o time se `revetb.prg` (sem granularidade por filial) já cobre
integralmente as necessidades atuais**, ou se a funcionalidade "por filial" foi migrada para outro lugar
não lido nesta análise.

---

## `ediimp.prg` — importação EDI de **disponibilidade de estoque do fornecedor** (não é custo/preço)

Cabeçalho do próprio arquivo (comentário original do autor, não removido): *"Importacao de arquivos de
disponibilidade de estoque do fornecedor"* (`ediimp.prg:6`). **Não atualiza custo de reposição nem preço
de venda.** O que faz:

1. Lê arquivos texto de layout fixo enviados por fornecedores via EDI (prefixo configurado por
   fornecedor em `EDIIMP->prefixo`), um arquivo por fornecedor/conferência (`codconf`)
   (`ediimp.prg:105-166`).
2. Para cada linha "02" do arquivo, extrai EAN, situação do item (`nSitIt`), quantidade disponível
   (`nQte`) e data de negociação (`dDtNego`), e grava/atualiza em `EDIDISP` (uma linha por produto ×
   fornecedor × data) (`ediimp.prg:229-420`).
3. **Efeito colateral em `MAT`**: quando o status do item indica bloqueio (`EDIDISP->DSTATUS == 2`), o
   sistema **liga `MAT->MBLOQPE`** (bloqueio de pedido antecipado, campo já documentado em
   `data-model/05...md`); quando o status não é 2, desliga — só grava se o valor mudou:
   ```
   If MAT->MBLOQPE <> (EDIDISP->DSTATUS == 2)
      MAT->(rec_lock(.t.)) ; MAT->MBLOQPE := (EDIDISP->DSTATUS == 2) ; MAT->(dbunlock())
   EndIf
   ```
   (`ediimp.prg:413-421`). **Esta é a única atualização de cadastro de produto (`MAT`) feita por este
   arquivo.**
4. Também atualiza a previsão de entrega de pedidos em aberto (`JCOMP->PDTPREV := EDIDISP->DDTNEG+1`)
   para pedidos ainda não atendidos do mesmo produto (`ediimp.prg:423-436`).
5. Regras de e-mail de alerta: **"Saldo EDI Negativo !!!"** quando a quantidade usada (`DUSADO+DBOLETOS`)
   excede a quantidade informada pelo fornecedor (`ediimp.prg:407-410,448-536` — assunto exato do
   e-mail em `ediimp.prg:509`); e **"Arquivo de Disponibilidade do Fornecedor com DATA invalida !!!"**
   quando a data de negociação informada pelo fornecedor é anterior à data do arquivo já processado
   (`ediimp.prg:277-281,992-1075` — assunto exato em `ediimp.prg:1049`).
6. Reserva de saldo para vendas na condição "boleto" (pedidos ainda não pagos): monta um array de
   produtos vendidos em boleto ainda não confirmados (`Produtos_Cond_Boleto()`,
   `ediimp.prg:753-871`) e, na primeira carga do dia, reserva parte do saldo disponível do EDI para esses
   pedidos (`EDI_Montar_Saldo_Boletos()`, `ediimp.prg:900-989`) — evita comprometer o mesmo saldo do
   fornecedor duas vezes.
7. Registros de disponibilidade com mais de 30 dias são removidos ao final da rotina
   (`ediimp.prg:194-212`).

**Conclusão de escopo**: `ediimp.prg` deveria ficar fora de qualquer reimplementação de
"custo de reposição / preço de produto" — é disponibilidade de estoque de fornecedor. A única regra que
pertence de fato ao domínio de cadastro de produto é o bloqueio automático de `MAT->MBLOQPE` pelo status
enviado pelo fornecedor.

---

## `edinfimp.prg` — importação/liberação de Nota Fiscal de entrada via EDI (não é cadastro de produto)

`function main()` (`edinfimp.prg:8`), nome interno de rotina `sen_nome='LIBERANF'` (`edinfimp.prg:42`) —
"libera nota fiscal". Lê arquivos texto de NF de entrada (layout "QIF"/Neogrid, com variantes de 6 ou 9
dígitos de número de NF controladas pela régua `_QIF_TAM_NF_ENT_NEOG`, `edinfimp.prg:17-22`) e:

1. Cria o cabeçalho da nota em `CABENT` (registro "01") com validação de duplicidade por
   CNPJ+NF+data de emissão+pedido, usando `SR_RECNO`/`Query` quando `CABENT` está em Oracle ou
   `DbSeek`/loop manual no modo DBF legado (`edinfimp.prg:117-191`). Chamado
   `EDI_StatusNota("P", ...)` para marcar a nota como "Pendente" após a criação
   (`edinfimp.prg:191`).
2. Grava os itens da nota em `DETENT` (registro "04"), convertendo EAN, quantidade, valores e alíquotas
   fiscais (ICMS/ICMS-ST/ICMS reduzido/IPI/desconto) a partir de posições fixas do layout texto
   (`edinfimp.prg:211-373`). Trata "caixa master" (EAN de caixa fechada que precisa ser convertido para
   o EAN13 do item + fator de multiplicação, via `Fu_master()`) (`edinfimp.prg:213-246`).
3. **Sumariza linhas duplicadas do mesmo item** dentro da mesma NF quando a filial de destino está na
   lista de filiais de "estoque regularizado" (`cFilEstReg()+"_"+cCdSpCaj3()`), somando quantidade em vez
   de criar uma segunda linha (`edinfimp.prg:290-340`) — comentário do autor referencia
   `PCR23118 - Invoice com linha duplicada`.
4. Valida os dados fiscais do item contra XML da NFe já recebido, via `Valida_Dados_XML_Entrada()`
   (`edinfimp.prg:278-288`) — fora do escopo desta leitura, mas é o ponto de checagem cruzada
   EDI-texto × XML-NFe.
5. Ao final de cada arquivo processado com sucesso, tenta liberar automaticamente a nota via
   `EDI_LiberaNF(...)` (`edinfimp.prg:412-415`) — **fora do escopo de custo/preço**, é fluxo fiscal de
   liberação de recebimento.
6. Arquivos processados são renomeados para `.ok` (sucesso) ou `.dup` (duplicado, não processado)
   (`edinfimp.prg:400-429`).

**Conclusão de escopo**: `edinfimp.prg` não altera cadastro de produto (`MAT`) em nenhum ponto lido —
é inteiramente sobre o documento fiscal de entrada (`CABENT`/`DETENT`). Nenhuma variante de custo de
reposição é tocada aqui; o custo só é calculado posteriormente por `rcusto.prg`/`rpreco.prg` a partir
dos documentos fiscais já liberados (`ERENT`/`ERECOMP`, que são o passo seguinte no fluxo de compras,
fora deste arquivo).

---

## `in86_gerabase.prg` — rotina de exportação fiscal (SPED/IN86), **totalmente desativada**, não é EDI de produto

Diferente do que o enunciado da tarefa presumia ("importação de dados de produto via EDI"), este arquivo
é uma **rotina de geração de arquivos de exportação para auditoria fiscal** (comentário de cabeçalho do
próprio arquivo: *"Geracao de Base de Dados para exportacao para IN86"*, `in86_gerabase.prg:6`) — gera
layouts como "4.1.1 Lançamentos Contábeis", "4.3.1 Notas Fiscais", "4.9.5 Cadastro de Materiais e
Serviços" etc., seguindo uma Instrução Normativa fiscal brasileira (provavelmente auditoria de ICMS/SPED
em formato pré-SPED). **É saída, não entrada — não importa nada via EDI.**

`Function main()` (`in86_gerabase.prg:21`) executa uma única linha de código real:

```
MyAlert("ROTINA DESATIVADA")
```
(`in86_gerabase.prg:23`), seguida de **todo o restante do arquivo (linhas 24-4768, praticamente 100% do
arquivo) dentro de um bloco `// ...` comentado linha a linha** (não é um único `/* */`, é comentário `//`
em cada linha — ainda mais explícito que `revetbe.prg`). Contém, como código morto, a rotina
`gera_495(cFilial)` (`in86_gerabase.prg:3375-3469`) que — se estivesse ativa — exportaria
`MAT->MFAB+MCOD` e `MAT->MDESC` para um arquivo texto de layout fixo por filial
(`/home4/in86/in86_4_9_5_<filial>.txt`), com uma data fixa hardcoded `"01012007"` no campo `DATACAD`
(`in86_gerabase.prg:3381,3423`) — um indício de que a rotina não é mantida há muito tempo (a data de
cadastro exportada nunca foi corrigida para refletir a data real do produto).

**Conclusão de escopo**: nenhuma regra deste arquivo deve ser portada. Está desativado e, mesmo se fosse
reativado, não tem relação com custo de reposição, preço de venda ou EDI de fornecedor.

---

## Mensagens de erro/alerta literais (consolidado)

| Mensagem | Origem | Contexto |
|---|---|---|
| `"ROTINA DESATIVADA"` | `revetbe.prg:12`, `in86_gerabase.prg:23` | Aviso de abertura de rotina desativada — todo o resto do corpo é código morto comentado. |
| `"ESSA ROTINA NAO PODE SER EXECUTADA EM PRODUCAO"` | `rpreco_simpl.prg:198` | `ALERT()` exibido e rotina abortada (`QUIT`) se detecta `AreaSistema("producao")`; também dispara e-mail para `fastsac@fastshop.com.br` e `wlbastos@br.ibm.com`. |
| `"Erro na chamada da funcao retCustoReposicao. Parametro cTipo invalido."` | `ganlib5.prg:17650` | `cTipo` fora de `{"R","J","A"}` ao chamar `RetCustoReposicao()`. |
| `"Esta rotina nao roda aos domingos"` / `GravaJob("rcusto", time()+" Esta rotina nao roda aos domingos.")` | `rcusto.prg:121,124` | Guarda condicionada à régua `_RCUSTO_DOMINGO == "SIM"`. |
| `"Esta rotina nao roda de sabado para domingo"` | `rcusto_simpl.prg:128` (aprox.) | Mesma guarda, variante de texto na versão homologação. |
| `GravaJob("rpreco", time()+" Esta rotina nao roda aos domingos.")` | `rpreco.prg:196` | Guarda incondicional (não depende de régua), diferente de `rcusto.prg`. |
| `"...REVETB(1)"` (log em `ftabpr_servicos.log`) | `revetb.prg:86,245,352` | Linha de preço de "mostruário" (`_M_`) legado, excluída. |
| `"...REVETB(2)"` | `revetb.prg:197` | `bgerlim<=0` ou `bvenlim<=0` após recálculo — linha excluída. |
| `"...REVETB(3)"` | `revetb.prg:626` | `MAT` não encontrado para o produto do item de preço — linha excluída. |
| `"...REVETB(4)"` | `revetb.prg:717` | `bpreco1<0` após recálculo — linha excluída. |
| `"...REVETBE(3)"` | `revetbe.prg:573,979` (código morto/desativado) | `bprcal<=0` — linha excluída (só relevante se a rotina for reativada). |
| `"Saldo EDI Negativo !!!"` | `ediimp.prg:509` | Assunto do e-mail quando `DUSADO+DBOLETOS > DQTE` informado pelo fornecedor. |
| `"Arquivo de Disponibilidade do Fornecedor com DATA invalida !!!"` | `ediimp.prg:1049` | Assunto do e-mail quando a data de negociação do fornecedor é anterior à data do último arquivo já processado. |
| `"IPI Ant: ... Alt.p/ ..."` / `"... NAO foi Alt.p/ ... verifique"` | `rpreco.prg:1278,1293` | Linha do relatório por e-mail `"ALT.DE IPI PELA ULTIMA COMPRA"` quando a alíquota de IPI do produto diverge da última compra. |

---

## Comentários do autor que revelam dúvida, bug conhecido ou dívida técnica

- `revetb.prg:132,420`: `// culik nok cade o AE? // mauroms ajustado` — um desenvolvedor questiona
  explicitamente se a regra de comissão para a tabela `"AE"` está correta ("cadê o AE?"), e outro
  registra ter "ajustado" sem explicar o quê — regra de comissão por tabela permanece historicamente
  incerta.
- `revetb.prg:124`: `// psdjenir // culik ok` — validação cruzada informal entre dois devs sobre a regra
  de comissão de 0,5% para as tabelas `68/71/72/73/LC/PS`.
- `rcusto.prg:152-192` (`// Para nao causar indisponibilidade - mauroms - Inicio`): confirma que a cópia
  direta da tabela `ec_ere` em produção já causou indisponibilidade, motivando a técnica de cópia com
  backup e marcador de "já copiado hoje" via `GANREGUA`.
- `ganlib5.prg:17658-17669`: bloco inteiro de regra de elegibilidade ao custo "bonificado" (CDPB) foi
  comentado (`// WDB CD ES ATADADISTA //`) e substituído por `lCDPB_BNF := .T.` fixo — sem explicação de
  por que a restrição original foi removida por completo em vez de ajustada. **Candidato forte a bug ou
  regressão não documentada** — ver seção de validação.
- `revetbe.prg:9-10`: `"Em acordo com Medeiros, Mauro e Danilo"` — a desativação de `revetbe.prg` foi uma
  decisão de negócio explícita e acordada (não um esquecimento), datada de 2020-03-13, no contexto da
  migração para Oracle (RFS36907 SP08).
- `in86_gerabase.prg`, corpo inteiro comentado com data de cadastro hardcoded `"01012007"` no meio do
  código morto — sinal de que a rotina não recebia manutenção havia anos antes mesmo de ser desativada.

---

## Pontos que exigem validação humana antes de virar código Java

1. **Relação `rcusto.prg` × `rpreco.prg`**: as duas rotinas calculam custo de reposição com fórmulas
   idênticas. Confirmar se ambas rodam em produção hoje (e por quê — redundância proposital? migração
   incompleta?) ou se uma delas está de fato obsoleta e pode ser ignorada na reescrita. Isso decide se a
   Fase 3 precisa reimplementar as tarefas extras de `rpreco.prg` (gestão de `M_OLD`, alerta de IPI,
   sanitização de `ECREPOS`/`ECREPOSUF`) como parte do motor de custo ou como jobs à parte.
2. **`lCDPB_BNF := .T.` incondicional em `RetCustoReposicao()`** (`ganlib5.prg:17657`): a regra de
   elegibilidade ao custo "bonificado" por UF/CD foi comentada e substituída por verdadeiro fixo. Antes
   de portar "quando usar `MCR_BNF` vs. `MVPREP`" para Java, confirmar com o time de precificação se essa
   é a regra vigente correta ou uma regressão.
3. **Assimetria de guarda de produção entre os pares `*_simpl`**: `rpreco_simpl.prg` recusa-se
   explicitamente a rodar em produção; `rcusto_simpl.prg` não tem a mesma trava. Confirmar se isso é
   intencional (talvez `rcusto_simpl` seja considerado seguro por operar sobre um único produto) ou uma
   lacuna de segurança operacional a corrigir na reescrita.
4. **Ausência de alçada/aprovação humana na formação de preço** (`revetb.prg`): o campo `baprov` é
   preenchido inteiramente por regras automáticas (`"AUTOMATICO"`, `"ok_cf.M"`, `"gan"`, `"ok"`). Se
   existir uma etapa de aprovação manual de preço em algum outro sistema/tela do GAN não lida nesta
   análise, ela precisa ser localizada antes de assumir que a formação de preço pode ser 100% automatizada
   no sistema novo.
5. **Semântica exata de `bpreco2`/`bpreco3`** em `revetb.prg:681` (derivados de `bpreco1` por fatores
   fixos `.82/.88` e `.82/.93`) — não há comentário confirmando a que canal/modalidade de pagamento cada
   um corresponde.
6. **Expansão da sigla "AVP"**: tratada aqui como "Ajuste a Valor Presente" por forte inferência
   (padrão de cálculo idêntico a uma deflação financeira, e comentário próximo `// Traz a valor
   presente` em `ganlib5.prg:5820`), mas a sigla nunca é expandida literalmente em nenhum comentário
   lido. Confirmar nomenclatura oficial com o time de precificação antes de nomear campos/classes em
   Java.
7. **`revetbe.prg` desativado**: antes de descartar de vez a granularidade de revisão de preço "por
   filial", confirmar com o time se essa necessidade foi de fato absorvida por `revetb.prg` (que não tem
   granularidade por filial, apenas por tabela nacional) ou se ficou uma lacuna funcional desde 2020.
8. **Piso/teto hardcoded de PIS e COFINS** em `rcusto.prg:520-523,1109-1112` (PIS 0,2%–1,65%; COFINS
   0,2% ou 0%–7,6%) — confirmar se esses são os limites legais vigentes (podem ter mudado desde a
   escrita do código) antes de fixá-los como constantes no sistema novo.
9. **Comissões hardcoded por número de tabela/linha** em `revetb.prg` (tabelas `"AR"`, `"68/71/72/73/LC/PS"`,
   `"58/92/FI"`, `"74/AE"`, `MPROD=="S800"`, linhas `"EL/UT/PR"`) — são regras de negócio reais e ativas,
   mas estão codificadas como literais espalhados pelo código-fonte, não em tabela de configuração.
   Recomenda-se, na reescrita, extrair para uma tabela de regras de comissão explícita, validando cada
   combinação com o time comercial antes de migrar (o próprio código já indica incerteza histórica sobre
   algumas delas — ver comentários "culik nok" acima).
