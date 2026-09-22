# Regras de Negócio: Ficha de Homologação de Produto (EFHPROD) e Código de Barras (ECADBAR)

> Engenharia reversa de regras de negócio (não modelo de dados) do sistema GAN (ERP Fast Shop S.A.),
> xHarbour/Harbour, banco Oracle via SQLRDD. Escopo: workflow de aprovação multi-departamental da
> Ficha de Homologação de Produto (`EFHPROD`), expurgo de fichas não aprovadas, cálculo de cubagem
> (`HCUB2`), e o cadastro/liberação de código de barras (`ECADBAR`) — incluindo a semântica real de
> `CODBAR` vs `CBARRA` vs `CODBARFS`.
>
> Este é o último dos 12 domínios da Fase 2. Documento complementar a
> `docs-claude/data-model/12-lista-casamento-e-residuais.md` (seções EFHPROD, linhas 360-491, e
> ECADBAR, linhas 494-535) — aquele documento mapeia campos, este documento reconstrói o
> comportamento (fluxos, validações, workflow, bugs).
>
> Lidos integralmente: `ean_correio.prg`, `ean_coleta.prg`, `cadean.prg`, `cad_codbar.prg`,
> `apura_cub_estoque.prg`, `checkcub.prg`, `ss_gan_ext_ecadbar.prg`. Para os arquivos gigantes
> (`ganlib1-6.prg`, `caixa_ecf.prg`, `caixa_lib.prg`, `cpmail.prg`, `funcoesmastersaf.prg`), foi feito
> grep de `efhprod->`/`EFHPROD->`, `ecadbar->`/`ECADBAR->`, `cbarra`/`CBARRA`, `HAP_C`/`HAP_F`/
> `HAP_CAD`/`HAP_CON`, seguido de leitura em profundidade das funções candidatas e suas dependências
> diretas (`ficha_aprov`/`est1_2`, `mp_bem_contabil`, `pega_fat`, `Retorna_EAN`, `cadcodbar`,
> `gera_ean`/`digean`/`digean2`, `geralog_ficha_homologacao`, `Apura_Cub_Estoque_NEW`,
> `MDM_gravar_dados_CadProd`).
>
> Toda regra cita `arquivo.prg:linha`. Trechos deduzidos sem confirmação explícita estão marcados
> **[INFERÊNCIA]**. Mensagens de erro/alerta são citadas literalmente entre aspas.

---

## 1. Workflow de Aprovação da Ficha de Homologação (`EFHPROD`)

### 1.1 A tela e o "botão" de aprovação

A ficha de homologação é editada pela função `est1_2(cSku)` (`ganlib6.prg:3363` em diante) — uma
tela de grade (`av[600]`) onde cada linha selecionável carrega, na posição de texto 80, um código de
ação (`xmn`). A ação de aprovação é a opção **`xmn==6`** (`ganlib6.prg:5240-5445`), liberada apenas
para usuários que pertençam a pelo menos um dos grupos envolvidos no processo
(`_desenv+_gnegocio+_cadastro+cLogContabil+"MARIE_JULIO_MILTONS_TAKASHI_"` — note o hardcode de
logins individuais ainda presente apesar do comentário `SR9226138 - Retirada de Hardcode de usuarios
desligados dos fontes do GAN`, sinalizando uma limpeza incompleta).

Antes de qualquer aprovação, a tela valida que todos os campos obrigatórios da ficha (`avvd`/`avvdc`,
lista dinâmica) e o `NCM` estejam preenchidos; se não, bloqueia com o alerta **"CAMPOS NAO
PREENCHIDOS"** (`ganlib6.prg:5254-5261`).

### 1.2 As quatro aprovações — não é um único clique, é "quem está logado decide o que acontece"

Não existe um formulário com quatro campos de assinatura. É um **único código de menu (`xmn==6`)**
que, a cada acionamento, verifica a qual grupo o usuário logado (`sen_nome`) pertence e grava a
aprovação correspondente **apenas se ela ainda estiver vazia** (`ganlib6.prg:5268-5361`):

| Aprovação | Campo | Grupo autorizado (régua/lista) | Confirmação exibida |
|---|---|---|---|
| Diretoria Comercial | `HAP_C` (+ `HAP_V`, `HAP_CC:="gan"`) | `_gnegocio` + `"MARIE_"` + `_desenv` | **"..., confirma aprovacao da Diretoria comercial ?"** |
| Depto. de Cadastro | `HAP_CAD` | `_cadastro` + `_desenv` | **"..., confirma aprovacao do Depto de Cadastro ?"** |
| Diretoria Financeira | `HAP_F` | `regua("_fiscalcad")` + `_desenv` | **"..., confirma aprovacao da Diretoria Financeira"** |
| Contabilidade (condicional) | `HAP_CON` (+ `HAP_ISENTO`) | `cLogContabil` (régua `_contabil`) + `_desenv`, **só se `lMpdoBem`** | **"..., Produto tera incentivo da MP do Bem ?"** |

Fonte: `ganlib6.prg:5268` (Comercial), `5308` (Cadastro), `5319` (Financeira), `5341` (Contábil).

**Achado central: a aprovação é PARALELA, não sequencial.** Cada ramo do `if/elseif` testa apenas
`empty(hap_x)` isoladamente — nenhum ramo exige que uma aprovação anterior já exista. Um usuário do
Depto. de Cadastro pode aprovar (`HAP_CAD`) antes mesmo da Diretoria Comercial ter aprovado
(`HAP_C`). Não há máquina de estados nem campo de "status do workflow"; o estado da ficha é
simplesmente a combinação instantânea dos quatro campos de aprovação. A ordem
"Comercial → Financeiro → Cadastro → Contábil" sugerida no enunciado da tarefa **não é imposta pelo
código** — é, no máximo, a ordem operacional esperada na prática do negócio.

**Restrição adicional na aprovação Comercial — acesso por linha de produto:** mesmo pertencendo ao
grupo `_gnegocio`, o aprovador só é autorizado se sua linha de acesso (`ftab_acess->alinha`, tabela
por usuário) contiver `"*"` (todas) ou a linha exata do produto (`efhprod->hlinha`)
(`ganlib6.prg:5272-5285`). **Bypass hardcoded:** usuários cujo login contenha `"MARIE_"` estão
sempre autorizados independentemente da linha (`ganlib6.prg:5290-5292`) — outro hardcode de usuário
individual sobrevivendo à limpeza mencionada no comentário `SR9226138`.

### 1.3 `HAP_CON` (Contabilidade) e a condição `lMpdoBem` — o que é "MP do Bem"

`lMpdoBem` não é uma configuração do produto; é o **retorno de uma função de elegibilidade fiscal**,
`mp_bem_contabil(cCodPro, @lElegivel)` (`ganlib1.prg:42732-42785`). "MP do Bem" é a **Lei/Medida
Provisória do Bem** (incentivo fiscal federal para determinados NCMs, ex.: informática). A função:

1. Busca o NCM do produto em `ECADNCM` (`ganlib1.prg:42750`).
2. Verifica se esse NCM está listado na tabela `FMPBEM` com uma janela de vigência (`DTINI`/`DTFIM`)
   que cubra a data corrente (`ganlib1.prg:42753-42774`) — só então o produto é considerado
   **elegível** ao incentivo.
3. **Se elegível**, a função só retorna "OK" (`lRet := .t.`) se `EFHPROD->HAP_CON` já estiver
   preenchido; caso contrário retorna `.f.` (`ganlib1.prg:42775-42779`).

Ou seja: `lMpdoBem` (usado em `est1_2`/`ganlib6.prg`) é essencialmente "este produto está numa faixa
de NCM elegível ao incentivo fiscal da Lei do Bem" — só então a quarta aprovação (Contabilidade)
passa a ser **obrigatória** para a ficha ser considerada completa. Produtos fora dessa lista de NCM
nunca precisam de `HAP_CON` para serem efetivados.

Ao dar a aprovação contábil, o sistema pergunta adicionalmente **"..., Produto tera incentivo da MP
do Bem ?"** e grava a resposta em `HAP_ISENTO` ("S"/"N") — um dado distinto da aprovação em si
(`ganlib6.prg:5343-5350`).

### 1.4 Efeito colateral da aprovação Financeira: aprova também exceções de ICMS pendentes

Ao gravar `HAP_F`, o mesmo bloco de código varre `FICM_EXC` (tabela materializada de exceções de
ICMS por produto/UF — ver `docs-claude/business-rules/06b-produto-servico-linha-fiscal.md` seção 3)
filtrando pelo `ECOD` do produto e aprova (`EAPROV := sen_nome`) qualquer linha ainda sem aprovação
(`ganlib6.prg:5329-5337`). **A aprovação financeira da ficha de homologação e a aprovação da exceção
fiscal de ICMS por produto/UF, que em tese são dois workflows distintos, colapsam num único clique.**

### 1.5 Bloqueio de venda: apenas o caso específico "MP do Bem" é reforçado no carrinho

`mp_bem_contabil()` não é chamada só na tela de ficha — é chamada também durante a **entrada do
produto na tabela de preço de venda**, dentro de `pega_fat()` (`ganlib1.prg:42313`, o `VALID` de
leitura de código de produto usado em telas de pedido/faturamento), especificamente em
`ganlib1.prg:42684-42725`. Se o produto for elegível ao incentivo e `HAP_CON` ainda estiver vazio, a
inclusão do item é recusada com o alerta **"Produto elegivel da MP do Bem, necessita aprovacao da
area contabil!"** (`ganlib1.prg:42690,42698,42713,42720`) — inclusive verificando cada componente de
um "conjunto"/kit (`STRU`/`ECADSTRU`) individualmente.

**Esse é o único bloqueio de venda condicionado a uma aprovação específica encontrado nesta
leitura.** Não há, nos trechos lidos, um bloqueio equivalente e explícito de venda para fichas com
`HAP_C`/`HAP_F`/`HAP_CAD` incompletos fora do cenário Lei do Bem — o bloqueio geral acontece de forma
indireta (ver 1.6).

### 1.6 O verdadeiro "gate" de vendibilidade: criação do registro em `MAT`/`ECADMAT`

Ao final do bloco `xmn==6`, depois de processar a aprovação do clique atual, o código testa se
**todas** as aprovações relevantes já existem:

```
if !empty(hap_c) .and. !empty(hap_f) .and. !empty(hap_cad) .and. If( lMpdoBem,(!Empty(hap_con)),.t.)
```
(`ganlib6.prg:5377`)

Só quando essa condição é verdadeira o sistema **cria (ou atualiza) o registro em `MAT`/`ECADMAT`**
para o produto (`ganlib6.prg:5378-5430`), copiando dezenas de campos de `EFHPROD` (dimensões, NCM,
ICMS, IPI, categoria de garantia/seguro etc.). **É a existência do registro em `MAT` — não um campo
de status — que efetivamente torna o produto pesquisável/vendável/estocável** em praticamente todo o
resto do sistema (PDV, pedidos, EDI, estoque). Enquanto qualquer uma das quatro aprovações
obrigatórias estiver faltando, o produto **nunca ganha um `MAT`**, e portanto não pode ser vendido,
comprado ou ter código de barras liberado em nenhuma tela que dependa de `MAT->(DbSeek(...))`
(que é a esmagadora maioria). Esse é o mecanismo de bloqueio geral — mais fundamental e mais
abrangente do que o bloqueio específico de `mp_bem_contabil()` descrito em 1.5.

Quando o bloqueio MDM está ativo (`lMdmAtivo`, régua `_MDMATIVO="SIM"`), a cópia de campos textuais
para `MAT` é pulada (`If !lMdmAtivo ... EndIf`, `ganlib6.prg:3685,5385`) — nesse cenário, o cadastro
mestre "de verdade" já veio do MDM e o GAN só mantém campos operacionais (cubagem, ICMS, IPI etc.).

### 1.7 Bloqueio total via MDM

Quando a régua `_MDMATIVO` = "SIM", a própria ação de aprovar (`xmn==6`) é interceptada no topo do
bloco e recusada com **"MDM ATIVO...^ Aprovacoes somente pelo sistema MDM"**
(`ganlib6.prg:5265-5267`). O mesmo padrão aparece em `ean_coleta.prg:34-37` (bloqueia toda a rotina de
coleta de EAN com **"MDM ATIVO...^ Alteracao, Inclusao ou Exclusão somente pelo sistema MDM"**) e em
`ganlib2.prg:8086-8089` (bloqueia o cadastro manual de código de barras com a mesma mensagem). Ou
seja: quando o MDM corporativo está no controle, **três telas GAN inteiras** (aprovação de ficha,
coleta de EAN físico, cadastro manual de código de barras) ficam completamente somente-leitura para
o operador — toda escrita deve vir da integração `MDM_gravar_dados_CadProd()` (`libintegra.prg`, ver
seção 4.8).

### 1.8 Auditoria: `LOG_FICHAH`

Toda alteração de campo em `EFHPROD` (comparação `Scatter` antes/depois, `aFichaAnt` vs `aDados`) que
esteja marcada com `"S"` numa tabela fixa de ~90 campos (`aDetalhe`, `ganlib6.prg:7060-7148`) gera uma
linha em `LOG_FICHAH` (campo, valor de/para, usuário, data, hora) via
`geralog_ficha_homologacao()`/`Gera_Log_Field_Ficha()` (`ganlib6.prg:7151-7217`). **Três campos são
explicitamente excluídos do log** (marcados `"N"` na tabela): `HAP_V` (aprovação de vendas, gravada
junto com `HAP_C`), `HAP_CC` (marcador fixo `"gan"`) e `HGPROD` (`ganlib6.prg:7101,7116,7103`) — ou
seja, mudanças nesses três campos específicos não deixam rastro de auditoria, ainda que `HAP_C`,
`HAP_F`, `HAP_CAD` e `HAP_CON` estejam corretamente auditados.

---

## 2. Expurgo de Fichas Não Aprovadas — três rotinas divergentes, três critérios diferentes

O enunciado da tarefa menciona "fichas abertas há mais de 30 dias sem aprovação completa são
expurgadas". A leitura do código revela que isso é, na verdade, **três mecanismos de purga distintos,
em três jobs diferentes, com limiares de dias e condições de aprovação que não coincidem entre si** —
achado relevante porque significa que o comportamento de "quando uma ficha pendente desaparece" não
tem uma única fonte de verdade no sistema atual.

### 2.1 `ean_correio.prg` (job diário) — expurga linhas de `EPREEAN`, não de `EFHPROD`

Este é um job (`GravaJob("ean_correio")`, `ean_correio.prg:240`) que varre `EPREEAN` (tabela de
pré-cadastro/coleta de EAN, fora do escopo estrutural deste documento mas usada extensivamente aqui)
e, para cada produto com ficha aberta há mais de **30 dias** e com pelo menos uma das aprovações
`HAP_C`/`HAP_F`/`HAP_CAD` faltando, **apaga a linha correspondente em `EPREEAN`** (não em `EFHPROD`):

```
If (empty(Efhprod->hap_c) .or. empty(Efhprod->hap_f) .or. empty(efhprod->hap_cad))
   If (Efhprod->hdata < date()-30)
      ... Delete from EPREEAN ...  (ou dele + rec_lock no DBF)
```
(`ean_correio.prg:145-166`)

**A ficha de homologação em si (`EFHPROD`) não é tocada por esta rotina.** O efeito prático é que o
produto simplesmente **deixa de aparecer na fila de coleta física de EAN** (`EPREEAN`) até que, se
algum dia for reaberto o processo, uma nova linha seja recriada. O job também envia, semanalmente, um
relatório de divergências de EAN por e-mail (grupo `.GTE_PRODU`) com três códigos fixos de
divergência (idênticos em `ean_coleta.prg`, ver seção 4.6):
1. **"EANFH divergente EAN fisico coletado"**
2. **"EAN validado no ECADBAR c/outro produto"**
3. **"Produto ja existe em ECADBAR com EAN validado"**

### 2.2 `cpmail.prg` Etapa 06/19 — expurga `EFHPR_CP` + `EFHPROD`, limiar real de 35 dias (rótulo diz "10 dias")

`cpmail.prg` é um job noturno/semanal com 19 "etapas" numeradas. A Etapa 06 exibe ao operador o texto
**"Etapa 06/19 - elimina todas fichas sem aprovacao e com mais de 10 dias na base..."**
(`cpmail.prg:789`) — mas o filtro efetivamente aplicado no SQL/DBF usa **`date()-35`**
(`cpmail.prg:801,812,829`), não 10. **O rótulo exibido ao operador está desatualizado em relação ao
código** — inconsistência confirmada, não inferida.

Condição real de exclusão (`cpmail.prg:791-848`, versões Oracle e DBF equivalentes):
- `HAP_C` **e** `HAP_V` ambos vazios (não considera `HAP_F`/`HAP_CAD`/`HAP_CC`/`HAP_CON`);
- `HDATA < hoje - 35`;
- o produto **ainda não existe** em `ECADMAT` (`NOT EXISTS ... WHERE MFAB=... AND MCOD=...`).

Quando a condição bate, a rotina primeiro apaga as linhas filhas em `EFHPR_CP` (`WHERE HTCOD IN
(SELECT HCOD FROM EFHPROD WHERE ...)`) e **só depois** apaga o próprio registro de `EFHPROD`
(`cpmail.prg:793-813` Oracle; `818-846` DBF) — aqui sim, o `DELETE FROM EFHPROD` real acontece.

### 2.3 `cpmail.prg` Etapa 11/19 — expurga `EFHPROD` (sem tocar `EFHPR_CP`), limiar de 60 dias

Etapa separada, rotulada corretamente desta vez: **"Etapa 11/19 - eliminar ficha de homologacao nao
aprovada com mais de 60 dias..."** (`cpmail.prg:1576`). Condição:

```
WHERE HAP_C IS NULL AND HAP_V IS NULL AND HAP_F IS NULL AND HAP_CC IS NULL
  AND HDATA <= (date()-60)
  AND NOT EXISTS (SELECT ... FROM ECADMAT ...)
```
(`cpmail.prg:1586-1596` Oracle; `1601-1616` DBF equivalente)

Diferente da Etapa 06, esta exige que **quatro** campos estejam vazios (`HAP_C`, `HAP_V`, `HAP_F`,
`HAP_CC`) — mas ainda **não considera `HAP_CAD` nem `HAP_CON`** na condição de exclusão, e **não
limpa `EFHPR_CP`** antes de apagar `EFHPROD` (potencial de deixar registros órfãos em `EFHPR_CP`, já
que a Etapa 06 fazia essa limpeza e a Etapa 11 não).

**Consequência prática:** uma ficha só com `HAP_CAD` preenchido (aprovação de Cadastro, mas nunca
Comercial/Financeiro/Vendas) e sem `MAT` associado **seria apagada por ambas as etapas 06 e 11**,
apesar de já ter recebido uma aprovação real — nenhuma das duas condições de exclusão verifica
`HAP_CAD`. **[Ponto de atenção para a reescrita]**: se esse comportamento não for intencional, uma
ficha parcialmente aprovada (mas não por Comercial) é indistinguível, para as rotinas de purga, de uma
ficha nunca tocada.

### 2.4 Relatórios de "fichas aprovadas" com critérios divergentes entre si

- `cpmail.prg` Etapa 18/19 ("relacao de fichas de homologacao aprovadas no dia anterior",
  `cpmail.prg:2384-2434`) lista como "aprovada" qualquer ficha com `HDTAPROV = ontem` **e**
  `HAP_C` não vazio — ou seja, dispara já na primeira aprovação (Comercial), não na aprovação
  completa, apesar do título do relatório dizer "APROVADAS".
- `cpmail_pe.prg` (`cpmail_pe.prg:259-300`) tem um relatório equivalente e mais rigoroso: exige
  `HAP_C`, `HAP_V` **e** `HAP_F` todos não vazios (ainda sem checar `HAP_CAD`/`HAP_CON`).

Dois relatórios com o mesmo propósito declarado ("produtos homologados/aprovados") usam definições
diferentes de "aprovado". **[Ponto de atenção para a reescrita]**: nenhuma das definições usadas nos
relatórios corresponde exatamente à condição de efetivação em `MAT` (seção 1.6), que é a única que
considera `HAP_CAD` e, condicionalmente, `HAP_CON`.

---

## 3. Cubagem (`HCUB2`) — hierarquia de fallback e um cálculo morto

### 3.1 Regra consistente: dimensão física (`MAT`) tem prioridade; `EFHPROD->HCUB2` é o fallback

Três rotinas de apuração de cubagem de estoque/nota fiscal aplicam exatamente a mesma regra:

1. Calcular `(MAT->MLARG2 * MAT->MALT2 * MAT->MPROF2) / 1_000_000_000` (dimensões em milímetros →
   m³) a partir do cadastro de materiais.
2. **Somente se esse valor for exatamente zero** (dimensões físicas não cadastradas em `MAT`), usar
   `EFHPROD->HCUB2 * quantidade` como valor de cubagem.

Confirmado em `apura_cub_estoque.prg:76-83` (versão DBF) e `:210-214` (`Apura_Cub_Estoque_NEW`,
versão Oracle) — apuração de cubagem ocupada em estoque por linha de produto/filial, rodando como job
(`GravaJob("apura_cub_estoque")`) — e em `checkcub.prg:82-96,121-141` (`roadshow_calc1`, ferramenta
interativa de conferência de cubagem de uma nota fiscal específica, que inclusive exibe ao operador
qual das duas fontes foi usada: **"Vlr Utilizado : Ficha"** ou **"...: CadMat"**).

### 3.2 Lista de Casamento (`ganlib3.prg`) — usa `HCUB2` diretamente, sem fallback para `MAT`, e o resultado parece nunca ser lido

No cálculo de autorização de entrega de item de Lista de Casamento (`ganlib3.prg:1010-1018`, dentro
do fluxo mais amplo de `EfetivarAF`/geração de AF a partir de `LSTCASAM`+`FCARP_CP`), a rotina não
aplica a hierarquia de fallback da seção 3.1 — usa **diretamente** `EFHPROD->HCUB2`:

```
AAdd (aProdutos,{Fcarp_CP->dCod,Fcarp_CP->dQte})
tb("EFHPROD")
nM3   := 0
nQtde := 0
If EFHPROD->(DbSeek (Fcarp_CP->Dcod))
   nM3   += EFHPROD->HCub2 * Fcarp_CP->dQte
   nQtde += Fcarp_CP->dQte
EndIf
close EFHPROD
```

**Achado — cálculo aparentemente morto:** `nM3` e `nQtde` são **reinicializados a zero a cada
iteração do laço** (linhas 1012-1013), imediatamente antes do único `+=` que os alimenta — ou seja,
cada iteração descarta o valor acumulado na iteração anterior; `nM3`/`nQtde`, ao fim do laço, refletem
apenas o último item processado, nunca a soma de todos. Buscando o restante do corpo da função
(`ganlib3.prg:1018-1077`), **nenhuma leitura de `nM3` ou `nQtde` foi encontrada** depois do laço —
apenas `aProdutos` (lista de código+quantidade, acumulada corretamente via `AAdd`) é de fato usada
posteriormente, sendo passada por referência ao chamador (`ganlib3.prg:548,575`). **[INFERÊNCIA,
alta confiança dentro do escopo lido]**: o cálculo de `nM3`/`HCUB2` neste ponto específico é código
morto/vestigial — talvez remanescente de uma validação de cubagem total que existiu e foi removida,
mantendo apenas a leitura da tabela como efeito colateral inofensivo. Isso **não invalida** o restante
da hierarquia de fallback (seção 3.1), que é usada ativamente em outras rotinas.

---

## 4. Código de Barras (`ECADBAR`) — `CODBAR` vs `CBARRA` vs `CODBARFS`

### 4.1 A fonte de verdade: `Retorna_EAN()`

A pergunta-chave do escopo — "qual a diferença exata entre `CBARRA` e `CODBAR`?" — é respondida com
alta confiança pela função central de resolução de EAN, `Retorna_EAN(cCodProd, cEAN, nOpcao, nPedido,
cEanMaster)` (`ganlib4.prg:57731-58007`), chamada em dezenas de pontos de impressão fiscal, EDI e PDV
(`caixa_lib.prg:19589,19622,21236,21330,29862`; `ganlib1.prg:42578`; `ganlib2.prg`; `gan_1.prg`;
`gera_iso008.prg`). A regra de decisão (opção padrão, `nOpcao=1`, `ganlib4.prg:57792-57803`, repetida
de forma equivalente nas demais opções):

```
if   ccreetiq == 'S' .and. !empty(ccbarra)     // produto foi reetiquetado
   cRet := if( nPedido>0, ccbarra, ccodbar )   // EDI de pedido de compra ao fornecedor: usa o EAN ORIGINAL (ccbarra)
                                                // demais contextos: usa o EAN ATUAL/corrigido (ccodbar)
elseif ccbarra <> ccodbar .and. !empty(ccbarra) // divergem e ainda nao houve reetiquetagem formal
   cRet := ccbarra                              // prefere o EAN ORIGINAL até a correção ser formalizada
else
   cRet := ccodbar                              // caso normal: nao ha original divergente
endif
```

**Conclusão confirmada (refina a hipótese [INFERÊNCIA] da Fase 1):** `CODBAR` é o EAN **corrente/
oficial** do produto no cadastro GAN — o valor usado por padrão em quase todo o sistema. `CBARRA` é o
EAN **original**, tal como recebido do fabricante/fornecedor antes de qualquer correção — preservado
deliberadamente porque, em pelo menos dois contextos, o valor original ainda precisa ser informado:
(a) EDI de pedido de compra ao fornecedor (`nPedido>0`) — o fornecedor espera o código que ele mesmo
emitiu, não o corrigido pelo GAN; (b) enquanto a divergência entre os dois códigos não foi formalizada
via `CREETIQ='S'` (reetiquetagem — ver 4.2), o sistema prefere devolver `CBARRA` em vez de `CODBAR`. A
hipótese original da Fase 1 ("CBARRA = como coletado") está **parcialmente correta em espírito, mas
imprecisa**: `CBARRA` não é qualquer coleta física genérica — é especificamente o **EAN original
emitido pelo fabricante/fornecedor**, mantido para compliance fiscal e para o próprio EDI com esse
fornecedor.

### 4.2 `CREETIQ` ("reetiquetagem") é o campo que decide qual EAN é o "correto" hoje

`CREETIQ` (`"S"`/`"N"`) sinaliza que o produto foi fisicamente **reetiquetado** — ou seja, o EAN
original do fabricante (`CBARRA`) foi substituído fisicamente por um novo código impresso pela Fast
Shop e esse novo código é o `CODBAR` atual. Enquanto `CREETIQ<>'S'`, um `CODBAR` diferente de
`CBARRA` é tratado como uma correção **ainda não formalizada no produto físico**, e por isso
`Retorna_EAN()` prefere devolver o `CBARRA` original (é o que está de fato impresso na caixa).

### 4.3 Confirmação externa independente: a ferramenta de extração rotula `CBARRA` como "EAN REGIME"

`ss_gan_ext_ecadbar.prg` (extração/exportação de `ECADBAR` para CSV por e-mail, mencionada no
escopo) grava o cabeçalho do CSV como:

```
"CODIGO;EAN;DESCRICAO;LINHA;USUARIO;CODBARFS;VALIDO;CONJUNTO;FORA DE LINHA;EAN REGIME;ETIQUETAR"
```
(`ss_gan_ext_ecadbar.prg:69`), onde a coluna **"EAN REGIME"** é preenchida com `Trim(ecadbar->CBARRA)`
(`ss_gan_ext_ecadbar.prg:99`) — logo após a coluna **"EAN"**, preenchida com `ecadbar->CODBAR`
(linha 91). Essa nomenclatura de negócio ("EAN Regime" vs "EAN") é consistente com o achado da seção
4.1: `CBARRA` é o EAN "sob o regime original" (do fabricante), distinto do EAN "corrente" do produto
no GAN. A mesma distinção aparece na tag fiscal `<cBarra>` do SAT/NFC-e (ver 4.9).

### 4.4 `CODBARFS` — código interno Fast Shop, com prefixo fixo, e que sobrescreve `CODBAR` quando presente

No cadastro manual de código de barras (`cadcodbar()`, `ganlib2.prg:8002-8279`, seção 4.5), o campo
`CODBARFS` é validado exigindo prefixo fixo `"78999999"` (`ganlib2.prg:8115,8225`) — a mesma faixa
usada por `gera_ean()` para EANs autogerados pela Fast Shop (seção 4.5.1). Sempre que `CODBARFS` e o
EAN informado (`CODBAR`) coexistem e divergem, o sistema **substitui `CODBAR` pelo valor de
`CODBARFS`** e avisa **"Os Codigos de Barras deste produto^foram igualados!"**
(`ganlib2.prg:8118-8120,8228-8230`). Ou seja, `CODBARFS` tem precedência sobre um `CODBAR` fornecido
manualmente — é o "código Fast Shop" que, quando existe, se torna também o `CODBAR` oficial.

### 4.5 Cadastro manual de código de barras (`cad_codbar.prg` → `cadcodbar()`)

`cad_codbar.prg` (72 linhas) é apenas o menu de entrada com duas opções: cadastrar código de barras
(`cadcodbar()`, definida em `ganlib2.prg:8002`) ou cancelar uma validação (`ElimPreValid()`,
`cad_codbar.prg:33-72`, que zera `ECADBAR->CVALID` e `EPREEAN->PVALID` para um produto).

Regras de `cadcodbar()`:

- **Bloqueio total sob MDM** (seção 1.7).
- **`CVALID=.T.` funciona como trava de edição/exclusão**: um registro só pode ser alterado ou
  excluído pela tela se **ainda não** estiver validado (`!CVALID .and. sn("Deseja alterar este
  registro?")` / `"Deseja excluir este registro?"`, `ganlib2.prg:8096,8185`). Uma vez validado, o
  registro só muda via nova rotina (ex.: `ElimPreValid`, que desfaz a validação primeiro).
- **`CVALID` só pode ser marcado manualmente por um subconjunto de usuários**: na edição, exige grupo
  `_desenv+"_MARIO"`; na inclusão nova, exige apenas `_desenv` (`ganlib2.prg:8127,8241`) — fora
  desses grupos, todo registro novo nasce com `CVALID="N"`.
- **Três checagens de unicidade independentes** antes de gravar: produto (`CODGAN`, ordem 2),
  código de barras (`CODBAR`, ordem 1) e código Fast Shop (`CODBARFS`, **ordem 3** — order não
  documentada na Fase 1) não podem já existir em outro registro — com mensagens **"Produto ja'
  cadastrado!"**, **"Codigo de Barras ja' utilizado em outro produto!"**, **"Codigo de Barras Fast
  Shop ja' utilizado em outro produto!"** (`ganlib2.prg:8136,8142,8148,8250,8255,8260`).
- **Geração automática opcional**: se o operador deixa o EAN em branco na inclusão, o sistema oferece
  **"Deseja que o sistema crie um EAN padrao Fast Shop automaticamente?"** e, se confirmado, chama
  `gera_ean()` (seção 4.5.1) tanto para `CODBAR` quanto para `CODBARFS` (`ganlib2.prg:8217-8222`).
- **Sincronização com `EPREEAN`**: toda alteração/exclusão em `ECADBAR` por esta tela é replicada em
  `EPREEAN` (comentário explícito `PR8815 - replicar manutenção na tabela epreean do ecadbar`,
  `ganlib2.prg:8156-8203`) — mantendo as duas tabelas (cadastro definitivo x staging de coleta)
  sincronizadas manualmente, sem chave estrangeira/trigger.

#### 4.5.1 `gera_ean()` — bug confirmado no dígito verificador

`gera_ean()` (`ganlib1.prg:7357-7363`) gera um EAN próprio da Fast Shop: prefixo fixo `"78999999"` +
4 dígitos sequenciais (`PegaID("EAN")`) + 1 dígito verificador calculado por `digean()`. **O próprio
código-fonte documenta, em comentário, que `digean()` está incorreto**:

> `function digean2( vx_cod)  //RFS13556  a funcao DIGEAN esta errada ! multiplicando os pares.`
> (`ganlib1.prg:7388`)

Apesar disso, `gera_ean()` continua chamando a função **antiga e reconhecidamente errada**
(`digean()`, não `digean2()`) — `ganlib1.prg:7361`. A validação de EAN usada nesta mesma tela de
cadastro manual (`vdean2()`, `ganlib1.prg:7316-7326`, usada em `cadcodbar()` via `vdean2(cBarFS)`,
`ganlib2.prg:8115`) **também** usa `digean()`, não a versão corrigida — então o sistema é
internamente consistente (gera e valida com o mesmo algoritmo), mas **potencialmente incompatível com
o algoritmo padrão GS1/EAN-13** usado por sistemas externos. A versão corrigida `digean2()` só é
usada para validar EAN/UPC/DUN-14 **coletados fisicamente de produtos reais** (`ganlib1.prg:73904,
73925`), nunca para os EANs autogerados pela própria Fast Shop. **[Ponto de atenção para a
reescrita]**: confirmar com a área fiscal/cadastro se os EANs autogerados (prefixo `78999999`) já
causaram rejeição em algum parceiro/scanner externo por dígito verificador inválido; ao reescrever, o
algoritmo correto de módulo-10 GS1 deve ser usado uniformemente, substituindo tanto `digean()` quanto
`digean2()`.

### 4.6 Coleta física de EAN (`ean_coleta.prg`) — tela interativa, não um batch

Diferente do que o nome sugere, `ean_coleta.prg` não é um job automático — é uma **tela interativa**
onde um operador físico digita/escaneia o EAN encontrado na embalagem real do produto e compara com o
EAN da ficha de homologação (`EpreEan->peanfh`, "EAN FH"). Fluxo (`fValidEan()`,
`ean_coleta.prg:344-856`):

1. Operador informa o EAN coletado (`cEan`) e, opcionalmente, as dimensões físicas da embalagem
   (altura/largura/profundidade/cubagem/peso) — que, se preenchidas, **sobrescrevem**
   `EFHPROD->HCUB2`/`HPESO2`, `MAT->MALT2/MLARG2/MPROF2/MPESO2` e `ECARACT->TALT2/TLARG2/TPROF2`
   (`ean_coleta.prg:441-539`) — ou seja, esta tela é também uma via de entrada para os dados físicos
   usados no cálculo de cubagem da seção 3.
2. Compara `EpreEan->peanfh` (EAN da ficha) com o EAN coletado. Se diferentes, marca
   `EpreEan->pdiverg := 1` ("EANFH divergente EAN fisico coletado", `ean_coleta.prg:616-624`).
3. Se coincidem, busca o EAN em `ECADBAR` (ordem 1, por `CODBAR`/índice de barras):
   - Se existe e pertence a **outro** produto e já está `CVALID`: `pdiverg := 2` ("EAN validado no
     ECADBAR c/outro produto", `ean_coleta.prg:673-681`).
   - Se existe mas não validado: corrige o `CODGAN` do registro de `ECADBAR` para o produto correto e
     valida (`ean_coleta.prg:682-725`).
   - Se **não** existe em `ECADBAR` por EAN, mas o **produto** já tem outro EAN validado (ordem 2):
     `pdiverg := 3` ("Produto ja existe em ECADBAR com EAN validado", `ean_coleta.prg:729-739`).
   - Se não existe de nenhuma forma: **cria um novo registro em `ECADBAR`**
     (`ECadBar->(Add_Rec(.t.))`) com `CODBAR := EpreEan->peanfh` — **note que o valor gravado é o EAN
     da ficha de homologação, não o EAN fisicamente coletado** (`ean_coleta.prg:786-833`).
4. **`CVALID` só é marcado `.T.` se o operador pertencer à régua `_VALIDA_LOG_DIMENSAO`**
   (`lValLogDim`, `ean_coleta.prg:94,641-646,701-703,757-762,804-809`) — coleta feita por um usuário
   sem essa permissão registra o EAN mas **não valida**, deixando o produto ainda bloqueado para os
   processos que exigem `CVALID` (ex.: exportação em `cadean.prg`, seção 4.7).
5. Toda alteração é logada campo-a-campo em `LOGVLEAN` via `fLogEanColeta()` (de-para, usuário
   implícito via `sen_nome`) — mecanismo de auditoria irmão do `LOG_FICHAH` da ficha de homologação.
6. Ao final, dispara e-mail de notificação ao grupo `.CADASTRO` (produção) ou `.TESTE_LOG`
   (homologação) com todas as alterações feitas na sessão (`fEnviaEmail_ean()`,
   `ean_coleta.prg:859-923`).

### 4.7 Correção sobre a Fase 1: `cadean.prg` **não é validação** — é exportação para o sistema de inventário

A Fase 1 caracterizou `cadean.prg` como "validação de EAN coletado contra o cadastro (`CVALID`)". A
leitura integral mostra outra coisa: `cadean.prg`/`fcadean()` (`cadean.prg:24-185`) é uma ferramenta
de **exportação em lote**, restrita a usuários da régua `_INVENTARIO` (`cadean.prg:87`), que varre
todo `ECADBAR`, filtra **apenas os registros já com `CVALID=.T.`**
(`ECADBAR->cValid .and. MAT->(DbSeek(ECADBAR->CODGAN))`, `cadean.prg:112,133`) e grava um arquivo texto
de largura fixa (`CODGAN`+`MDESC`+`CODBAR`) em `/home4/samba/inventario/`, com opção de também gerar
um CSV e enviá-lo por e-mail — claramente para alimentar um sistema externo de inventário/contagem de
estoque com o EAN oficial de cada SKU. `CVALID` aqui é usado como **filtro de saída** (só exporta o
que já foi validado), não como algo que esta rotina em si define ou altera.

### 4.8 Integração MDM (`libintegra.prg`) — única origem confirmada de `CBARRA`/`CTIPO`

A função `MDM_gravar_dados_CadProd()` (`libintegra.prg:11838` em diante) é o ponto de gravação da
integração de cadastro de produto vinda do MDM corporativo. É a **única rotina localizada nesta
leitura que efetivamente grava o campo `CBARRA`** (fora de rotinas de extração/cópia que só leem):

```
ecadbar->codgan := cSKU
ecadbar->cuser  := cUser
ecadbar->cvalid := .t.          // sempre validado quando vem do MDM
ecadbar->codbar := cEAN         // EAN "comercial", campo 46 da mensagem MQ? (ver abaixo)
ecadbar->ctipo   := Val(cTipoBarra)
ecadbar->cbarra  := cCodigoBarra // codigo distinto, tipado por ctipo
ecadbar->creetiq := cReetiquetar
```
(`libintegra.prg:12296-12304`)

`cTipoBarra` e `cCodigoBarra` vêm dos campos 46 e 47 de uma mensagem MQ recebida do MDM
(`aLinha_MessageMQ[46]`/`[47]`, `libintegra.prg:11409-11410`) — ou seja, o próprio MDM envia
explicitamente **dois códigos de barras tipados** por produto (o comercial/`CODBAR` e o
`CBARRA`/tipado por `CTIPO`), reforçando que `CBARRA` não é um artefato de coleta manual, mas um dado
de negócio de primeira classe também no cadastro corporativo. `CTIPO` é decodificado contra uma
tabela de domínio `TP_BARRA` (`codigo`/`descricao`, consultada em `Mostra_Detalhe_EAN`,
`ganlib2.prg:58026-58028`) — os valores específicos de tipo não foram enumerados nesta leitura.
`EFHPROD->HTPCODBAR` também é gravado a partir do mesmo `cTipoBarra` (`libintegra.prg:12623`),
confirmando que o "tipo de código de barras" é replicado tanto na ficha quanto no cadastro de EAN.
A mesma rotina cria/atualiza `EPREEAN` já **totalmente validado** (`pvalid := .t.`, `puserfh:="MDM"`,
`pvlemb:="S"`, `libintegra.prg:12307-12328`) — o MDM não passa pelo fluxo de divergência humana
descrito em 4.6.

### 4.9 Uso fiscal: tag `<cBarra>` do SAT/NFC-e

Em `caixa_ecf.prg` (função `Gera_SAT_Itens`, `caixa_ecf.prg:9467` em diante), a tag `<cBarra>` do XML
do SAT/NFC-e (aplicável a partir da regra `_DT_NT2020.005` — Nota Técnica 2020.005 do SAT/NFC-e) só é
emitida quando `ECADBAR->CODBAR <> ECADBAR->CBARRA` e o EAN principal não é `"SEM GTIN"`:

```
If Date() >= ctod(regua("_DT_NT2020.005",.f.)) .and. ecadbar->(DbSetOrder(2),DbSeek(hSAT_Itens:CPROD_IMPR))
   if ecadbar->codbar <> ecadbar->cbarra .and. hSAT_Itens:CEAN <> "SEM GTIN"
      AAdd(aLinhas,"<cBarra>" + ecadbar->cbarra + "</cBarra>")
```
(`caixa_ecf.prg:9560-9566`)

Ou seja, o fisco só recebe o EAN "original" (`CBARRA`) quando ele diverge do EAN comercial corrente
(`CODBAR`, que já foi emitido em `<cEAN>` alguns pontos acima) — consistente com a interpretação de
"EAN sob o regime/GTIN tributável" (nomenclatura da própria Nota Técnica do SAT: `cEAN` = GTIN da
unidade comercial, `cBarra`/`cEANTrib` = GTIN de referência tributária) e com o rótulo "EAN REGIME" do
CSV de extração (seção 4.3).

---

## 5. `cad_mastersaf.prg` / `funcoesmastersaf.prg` — dependência do SPED/SAFX na aprovação financeira

Nas rotinas de geração de registros fiscais SAFX (livro fiscal eletrônico), quando um produto não tem
registro em `EGRPMAT`/`ERECOMP` (fluxo alternativo, `lErecomp_`), a data de referência do registro
fiscal (`dData`) é obtida **fazendo parsing do texto de log da aprovação financeira da ficha**:

```
If EFHPROD->( DbSetOrder(1), DbSeek(cCod_Prod_Orig_) )
   dData := CtoD(SubStr(EFHPROD->hlogap_f,12,08))
```
(`funcoesmastersaf.prg:2868-2869,2981-2982`)

`HLOGAP_F` é um campo de **texto livre** ("login" + espaço + "dd/mm/aa", formato de exibição definido
em `ganlib6.prg:5323`: `padr(sen_nome,10," ")+" "+dtoc(date())`), e esta rotina depende da posição
fixa de caracteres 12-19 para extrair a data — um acoplamento frágil entre um campo de exibição
textual da ficha de homologação e um processo fiscal downstream (geração de SPED). Qualquer mudança
futura no formato de `HLOGAP_F` (ex.: nome de usuário mais longo que 10 caracteres, adicionado sem
ajustar o `padr`) quebraria silenciosamente esta extração de data. **[Ponto de atenção para a
reescrita]**: o modelo relacional deveria expor `HDTAPROV`/uma data de aprovação financeira
estruturada diretamente, em vez de depender de parsing de texto formatado.

---

## Pontos que exigem validação humana antes de reescrever em Java

1. **Ordem de aprovação não sequencial (seção 1.2):** confirmar com a área de Cadastro/Fiscal se a
   ausência de uma máquina de estados (aprovações em qualquer ordem, por qualquer aprovador
   autorizado) é intencional ou uma lacuna histórica. Uma reescrita ingênua que force a ordem
   "Comercial → Financeiro → Cadastro → Contábil" mudaria o comportamento observado em produção.
2. **Bypass hardcoded de usuário (`"MARIE_"`) na restrição de linha de aprovação Comercial**
   (`ganlib6.prg:5290-5292`) e no menu de acesso à aprovação em geral (`"MARIE_JULIO_MILTONS_
   TAKASHI_"`, `ganlib6.prg:5240`): confirmar se esses usuários/privilégios ainda devem existir na
   reescrita ou se são dívida técnica a eliminar (o próprio código já sinaliza, via comentário
   `SR9226138`, uma limpeza de hardcodes que ficou incompleta).
3. **Três rotinas de expurgo com limiares e condições divergentes (seção 2):** decidir, para a
   reescrita, qual critério é o "correto" — 30 dias (`EPREEAN`, `HAP_C`/`HAP_F`/`HAP_CAD`), 35 dias
   (`EFHPROD`+`EFHPR_CP`, `HAP_C`/`HAP_V`), ou 60 dias (`EFHPROD`, `HAP_C`/`HAP_V`/`HAP_F`/`HAP_CC`).
   Nenhuma delas considera `HAP_CAD` ou `HAP_CON` na decisão de expurgo, apesar de ambos serem
   aprovações válidas do workflow — validar se isso é intencional.
4. **Rótulo divergente do código na Etapa 06/19 de `cpmail.prg`** ("10 dias" no texto exibido vs. 35
   dias no filtro real): confirmar qual era a intenção original antes de portar a regra.
5. **Bug confirmado no dígito verificador de EAN autogerado (`gera_ean`/`digean`, seção 4.5.1):**
   validar com a área fiscal se EANs com prefixo `78999999` já geraram rejeição em parceiros/scanners
   externos; decidir se a reescrita deve usar o algoritmo padrão GS1 (que pode diferir de ambas as
   implementações atuais, `digean()` e `digean2()`).
6. **Cálculo de cubagem aparentemente morto em `ganlib3.prg:1010-1018` (seção 3.2):** confirmar se
   `nM3`/`nQtde` (recalculados e nunca lidos, dentro do escopo desta leitura) são realmente
   vestigiais ou se há um uso em outro ponto do fluxo de `LSTCASAM` não coberto por este documento
   (que documenta principalmente `EFHPROD`/`ECADBAR`, não o ciclo de vida completo da lista).
7. **Semântica de `CODBAR`/`CBARRA`/`CODBARFS` (seção 4):** esta reconstrução tem alta confiança por
   estar apoiada em três fontes independentes que convergem (`Retorna_EAN()`, o rótulo "EAN REGIME"
   da ferramenta de extração, e a regra de emissão da tag fiscal `<cBarra>`) — ainda assim,
   recomenda-se confirmar com a área fiscal/cadastro antes de modelar os três campos como conceitos
   de domínio distintos (`ean_comercial_atual`, `ean_original_fabricante`, `ean_interno_fastshop`) na
   reescrita, em vez de replicar os três campos "soltos" como no legado.
8. **Acoplamento entre `HLOGAP_F` (texto) e geração de SPED/SAFX (seção 5):** validar se a extração
   de data por posição de caractere ainda é usada em produção e planejar a migração para uma data
   estruturada.
9. **Efeito colateral da aprovação financeira sobre `FICM_EXC` (seção 1.4):** confirmar se a área
   fiscal está ciente de que aprovar a ficha de homologação também aprova, silenciosamente, quaisquer
   exceções de ICMS por UF ainda pendentes para aquele produto.
10. **Divergência entre os dois relatórios de "fichas aprovadas" (seção 2.4):** decidir qual definição
    de "aprovado" é a correta para reports/dashboards na reescrita.
