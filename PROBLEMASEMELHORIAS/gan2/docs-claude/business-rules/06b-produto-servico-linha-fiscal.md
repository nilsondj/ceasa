# Regras de Negócio: Produto-Serviço Vinculado, Linha de Produto e Regra Fiscal de ICMS por Produto

> Engenharia reversa de regras de negócio (não modelo de dados) do sistema GAN (ERP Fast Shop S.A.),
> xHarbour/Harbour, banco Oracle. Escopo: vínculo produto×serviço (garantia estendida, seguro,
> instalação, AppleCare), linha de produto (`ELINHA`) e regra fiscal de exceção de ICMS por
> produto/UF com vigência (`FICM_EXC`/`FICM_DTGRP`/`FICM_GRP`).
>
> Lidos integralmente: `altprserv.prg`, `monitor_servicos.prg`, `rel_prod_incon.prg`,
> `regrastrib.prg`, `ter_cpf.prg`. Para `ganlib1-6.prg` (60-90 mil linhas cada), foi feito grep de
> declarações `FUNCTION`/`STATIC FUNCTION` por palavras-chave do domínio, seguido de leitura do
> corpo das funções candidatas e de suas dependências diretas (`AdicionaServ`, `PopulAviCm`,
> `ZeraCondExcICM`, `IncluialteraGrpExc`, `CriaFicmporEcadMat`, `AddficmPorEcadMat`,
> `AddFicmPorEcadMatOracle`, `Produto_Elegivel_Servico`, `ServicoElegivel`, `ExisteMat`,
> `PreencherCheckList`, `TemServicoAppleCareVinculado`). Documento complementar a
> `docs-claude/data-model/05-catalogo-produtos-cadastros-tecnicos.md` (formato/campos das tabelas
> `EPRODUT`, `PRODSERV`, `ELINHA`, `FICM_EXC`, `FICM_DTGRP`) — este documento foca no *comportamento*
> (como/quando as regras são aplicadas), não na estrutura de dados.
>
> Toda regra cita `arquivo.prg:linha` ou nome de função. Trechos deduzidos sem confirmação explícita
> estão marcados **[INFERÊNCIA]**.

---

## 1. Vínculo Produto × Serviço — dois mecanismos distintos e não unificados

O código revela **duas famílias de mecanismos completamente diferentes** para "produto tem serviço
vinculado", cada uma cobrindo um subconjunto de tipos de serviço. Não há uma única fonte de verdade;
uma reescrita precisa decidir se unifica ou replica essa dualidade.

### 1.1 Mecanismo A — "pseudo-produto" em `MAT` (Garantia Estendida, Seguro, Quebra, AppleCare)

Para garantia estendida (GX/G2/G3), seguro/seguro-roubo (GS), seguro e quebra, quebra acidental,
combo e AppleCare, o sistema **não usa `PRODSERV`**. Em vez disso, ele cria um registro adicional em
`MAT` (`ECADMAT`) cujo `MFAB` é o prefixo do tipo de serviço (`GX`, `G2`, `G3`, `GS`, etc.) e cujo
`MCOD` é o código-base (12 posições) do produto físico associado — ou seja, o "serviço vinculado a um
produto" É, ele próprio, um SKU sintético no catálogo de produtos, não uma linha de associação em
tabela separada.

- A criação desses pseudo-produtos é feita pela função `AdicionaServ(aVetGar)`
  (`ganlib6.prg:7508-7545`), chamada a partir da tela de ficha de homologação (`ganlib6.prg:5123`,
  `5169`) quando o operador confirma a criação de códigos de Garantia Estendida/Seguro para um
  produto recém-elegível (`hgarfabmes <= 24` meses habilita GX; `<= 12` meses habilita também G2/G3
  — `ganlib6.prg:5116-5122`).
- `AdicionaServ` preenche campos mínimos obrigatórios de `MAT` (unidade "PC", dimensões/peso = 1,
  `MTIP="P"`, `MVPREP=1`, `MTABFOR=1`) e resolve `MLINHA` buscando em `ELINHA` pela ordem 2
  (indexada por `NSIGLA`, confirmado por `lib_bi.prg:2368` — `SELECT ... NSIGLA ... FROM ELINHA` — e
  por `gan_2.prg:21233-21234`) usando como chave de busca o próprio prefixo de 2 letras do serviço
  (`GX`, `G2`, `G3`, `GS`). Ou seja, existe uma linha de produto cuja **sigla** é literalmente igual
  ao prefixo de fabricante do serviço (ex.: linha "YX" tem `NSIGLA="GX"`); é essa linha que fica
  gravada em `MAT->MLINHA` do pseudo-produto de serviço. Se o `MAT` do serviço já existir, a função
  não faz nada (o comentário do `else` alerta que existiria duplicidade, mas o alerta está comentado
  — `ganlib6.prg:7537-7538`). Fonte: `ganlib6.prg:7508-7545`.
- `MFAB` para o custo/preço é **sempre** um dos três códigos GX/G2/G3 (Garantia Estendida em 3
  faixas de vigência) — confirmado por `altprserv.prg` (rotina de atualização em lote de custo/preço
  desses pseudo-produtos, comentário `// GX e G2 e G3`, `altprserv.prg:263-269`) e por
  `AtualizaCusto()` (`altprserv.prg:383-536`), que cria o `MAT` do zero (`MFAB="GX"/"G2"/"G3"`,
  `MLINHA="YX"/"Y2"/"Y3"` fixos, `MPROD="GX"` sempre) quando ele ainda não existe, ou apenas atualiza
  custo (`MVPREP`, `MREPS`, `MCR_BNF`, `MCRAVP_BNF`, `MCRJUR_BNF`) quando já existe.
- **A própria existência do registro em `MAT` é o sinal de elegibilidade.** A função central que
  resolve "este produto pode vender este tipo de serviço?" é `Produto_Elegivel_Servico(cCodProd,
  cTipoServ)` (`ganlib1.prg:71487-71592`). Para os tipos garantia/combo/seguro/quebra
  acidental/seguro-e-quebra/AppleCare, ela delega para `ExisteMat(lMatOracle, cCodProd, cTipoServ)`
  (`ganlib1.prg:71634-71640`), que apenas testa se existe uma linha em `MAT` (ou `ecadmat` no
  Oracle) com `MFAB = cTipoServ` e `MCOD = Left(cCodProd,12)`. Não há flag booleano explícito de
  elegibilidade para esses tipos — é puramente existencial.
  - Para garantia/combo especificamente, há uma camada extra: mesmo existindo o `MAT`, o produto só é
    considerado elegível se **não existir** exceção vigente em `EGAREXC` (tabela de exceção de
    garantia por produto, chave `GCOD = cTipoServ+Left(cCodProd,12)`) — ou se a exceção encontrada já
    tiver vencido (`Date() > GDTFIM`, verificado sobre o **último** registro da varredura, não sobre
    o de vigência mais recente por ordenação explícita — `ganlib1.prg:71524-71551`). Ou seja,
    `EGAREXC` funciona como uma lista de **bloqueio temporário** de venda do serviço para aquele
    produto específico, sobreposta à regra de existência do pseudo-produto em `MAT`.
  - Para `"GK"` (elegibilidade POSA Virtual), a fonte é outra: tabela
    `ELEGIBILIDADE_POSA_VIRTUAL` filtrada por `SKU_PRODUTO` e `ATIVO='S'`
    (`ganlib1.prg:71573-71578`).
- Para **Instalação** e **Suporte Digital 24h** (tipos cobertos por `regua("_INSTALACAO")`,
  `regua("_NIO")` e `regua("_SUPORTEDIG")`), a elegibilidade **não** é existencial — é resolvida por
  `ServicoElegivel(lMatOracle, cCodProd, cTipoServ)` (`ganlib1.prg:71599-71630`), que lê
  **dinamicamente** o campo `M<cTipoServ>` do próprio `MAT` (ex.: se `cTipoServ="GY"`, lê
  `MAT->MGY`), com valores esperados `"S"`/`"N"`. Se o campo estiver vazio/indefinido no nível do
  SKU, a função cai para o nível de família de produto: busca `EPRODUT` por `PCOD = MAT->MPROD` e lê
  o campo homônimo com prefixo `P` (`EPRODUT->P<cTipoServ>`), tratando `"S"` como elegível. **Isto é
  a confirmação funcional do relacionamento `MAT.MPROD → EPRODUT.PCOD` como mecanismo de "valor
  padrão por família de produto, com override pontual por SKU"** — já mapeado estruturalmente no
  documento de dados, mas aqui confirmado como regra de negócio ativa. Fonte:
  `ganlib1.prg:71599-71630`.
  - A tela `Consulta_Instalacao()` (`monitor_servicos.prg:1127-1179`) é a interface de manutenção
    manual desse flag para o serviço de instalação: exibe elegibilidade "GAN" (`MAT->MGI in {"S","*"}`)
    e "API" (resultado de `API_VerificaProdutoElegivel(cCodProduto,"GET",...,"v2")`, uma integração
    externa) lado a lado, e permite habilitar/desabilitar manualmente gravando `MAT->MGI` e
    propagando via `API_VerificaProdutoElegivel(cCodProduto,"PUT",...)`. **Nota:** o campo consultado
    aqui é `MGI`, não um campo dinâmico `M<tipo>` — ou seja, a elegibilidade de instalação tem, na
    prática, dois caminhos que podem divergir: o campo fixo `MGI` (usado nesta tela) e o campo
    dinâmico resolvido por `ServicoElegivel` para o `cTipoServ` específico passado por quem chama
    `Produto_Elegivel_Servico` **[INFERÊNCIA — não foi encontrada, na amostra lida, a ligação direta
    entre `MGI` e o parâmetro `cTipoServ` de instalação; risco de os dois mecanismos divergirem]**.

### 1.2 Mecanismo B — tabela `PRODSERV` (serviço de Entrega/Instalação vinculado por pedido/tabela, com vigência)

A tabela `PRODSERV` (`CODPRODUTO`+`CODSERVICO`, com `DT_INICIO`/`DT_FIM` de vigência — já mapeada
estruturalmente no documento de dados) é usada num contexto mais restrito e operacional: resolver
**qual código de serviço de entrega/instalação/montagem** deve ser aplicado a um produto vendido, no
momento da confirmação do check-list de entrega. Função central: `PreencherCheckList(lEditar,
nEmpresa, cFilial, nPedido, cTabela, dDtEntrega, cCodProduto, lComGB)` (`ganlib2.prg:847` em diante).

Regra de resolução (`ganlib2.prg:911-962`):
1. Busca em `PRODSERV` por `CODPRODUTO = cCodProduto` (ordem 2, `CODPRODUTO+CODSERVICO`).
2. Para cada linha encontrada, verifica se a **data de entrega do pedido** (`dDtEntrega`) está dentro
   da janela `[DT_INICIO, DT_FIM]` daquela associação produto-serviço. Se estiver, é candidata.
3. Entre as candidatas, verifica se o serviço tem preço cadastrado em `PRECOSERV` para a tabela de
   venda de origem do pedido (`cTabOrigem`, resolvida a partir de `FCARPED->CTAB`/`CCODTABOR` quando
   a tabela é do tipo "LC_FL_"). Só um serviço com preço vigente naquela tabela é aceito.
4. **Não há regra de desempate/prioridade explícita**: o laço percorre todas as linhas de `PRODSERV`
   na ordem física do índice e **a última linha que satisfizer as duas condições (vigência + preço
   cadastrado) sobrescreve `cCodServico`** — não há `Exit`/`break` ao encontrar a primeira
   correspondência válida (`ganlib2.prg:919-937`). Se um produto tiver, por erro de cadastro, duas
   linhas de `PRODSERV` com janelas de vigência sobrepostas, o serviço aplicado é
   **imprevisível/dependente da ordem física dos registros**, não da mais recente ou mais específica.
   **[Ponto de atenção — revisão de negócio recomendada antes de portar]**.
5. **Bug confirmado na variante Oracle da mesma função** (`ganlib2.prg:939-962`, ramo
   `isTableOracle("prodserv")`): a consulta SQL usa
   `WHERE codproduto=? and dt_inicio>=? and dt_fim<=?` com os parâmetros
   `{cCodProduto, prodserv->dt_inicio, prodserv->dt_fim}` (`ganlib2.prg:941-944`) — ou seja, os
   parâmetros de data são lidos do **próprio alias `prodserv`, que neste ramo é uma tabela Oracle sem
   registro corrente posicionado** (não há `dbseek`/`dbgotop` anterior nesse trecho), em vez de usar
   `dDtEntrega` (a data de entrega real do pedido). O próprio código deixa evidência de que a versão
   correta foi testada e revertida: há uma linha comentada logo abaixo,
   `// aRetprodserv := QueryH(cSqlprodserv, { cCodProduto, dDtEntrega, dDtEntrega }, 2) -- Movida a
   linha para teste - chamart` (`ganlib2.prg:946`), mostrando que a forma com `dDtEntrega` foi escrita
   e depois substituída pela forma ativa que usa campos de um alias não posicionado. **Isto é, com
   alta confiança, um defeito real em produção no caminho Oracle** (a condição de vigência da
   entrega efetivamente não filtra pela data do pedido) — precisa de validação com a equipe antes de
   decidir se a regra correta a portar é a comentada (`dDtEntrega` para os dois parâmetros) ou outra.
   Fonte: `ganlib2.prg:939-961`, comentário revelador na linha 946.
6. O serviço resolvido (`cCodServico`) então determina qual check-list de perguntas de entrega
   (`SERVCHK`→`CHKSERV`→`ITCHKSERV`) deve ser exibido ao instalador/conferente, com filtragem adicional
   por "com ou sem instalação" (`lComGB`, aplicado via `ITCHKSERV->APLICACAO $ "CE"/"SE"` —
   `ganlib2.prg:1025`). Esse check-list é o propósito final de `PreencherCheckList`; a
   resolução de `PRODSERV` é apenas o primeiro passo.

Outros usos de `PRODSERV` confirmados, mesmo padrão de vigência por data de referência do documento
(pedido de compra `CPDT`, data do documento de venda `SDTDOC`, data de montagem `CDTASSEM`):
- `ganlib3.prg:40938-41001` e `41060-41267` — resolução de serviço vinculado para itens de pedido de
  compra/carga (`FCARP_CP`) e para devolução/nota fiscal complementar (`FRSCOMP`/`FRSAID`).
- `ganlib4.prg:59941-59993` e `60348-60400` — mesma lógica de resolução no fluxo de assemblagem/carga,
  desta vez também recuperando `PRC_MINIMO`/`PRC_VENDA` de `PRECOSERV`.
- `ganlib3.prg:1632` — uso *diferente*: aqui `PRODSERV` não resolve vigência por data, apenas checa
  **existência** de qualquer linha para o produto cujo `CODSERVICO` comece com um prefixo de "suporte
  digital" (lista `regua("_SUPORTEDIG")`), para decidir se exibe a mensagem "possui suporte digital"
  na tela de venda (contexto de cortesia de campanha `ESERVCORT`/`ESERVCORT_CP`/`ESERVCORT_TB`) —
  outro exemplo de mistura entre o Mecanismo A (elegibilidade via `Produto_Elegivel_Servico`, chamado
  logo abaixo em `ganlib3.prg:1648`) e o Mecanismo B (`PRODSERV`) para o **mesmo tipo de serviço**
  ("GY"/suporte digital), dependendo do caminho de código.

### 1.3 AppleCare — vínculo a nível de pedido/nota, não de cadastro de produto

Diferente dos dois mecanismos acima (que vinculam serviço a um *cadastro* de produto),
`TemServicoAppleCareVinculado(Empresa,Filial,Pedido,Tabela,cSKU,cCliente,cTabela)`
(`ganlib6.prg:11249-11278`) verifica se **uma venda específica** (pedido) já tem um serviço AppleCare
lançado, consultando a tabela de serviços do pedido (parâmetro `cTabela`, tipicamente `FRSERV`) por
`GEMP+GFIL+GPED+GTAB` com `GSERV IN (<tipos AppleCare>)` e `GSTATUS IS NULL` (não cancelado),
cruzando por cliente e SKU (com tratamento especial para SKU prefixado por `"99"`, indicando produto
avulso/kit — compara apenas os 12 dígitos finais do código). Os tipos de serviço AppleCare elegíveis
vêm de `TiposServicosAppleCare()` (`ganlib6.prg:11304-11312`), que decodifica a régua `_APPLECARE`
(lista de siglas separadas por `_`) via `ConverteSiglaToTipo()`. Há ainda `NotaFiscalAppleCare`
(`ganlib6.prg:11285-11300`), que verifica vínculo pela tabela `FTABAPPLECARE` por NF+série — um
terceiro ponto de verdade para "esta venda tem AppleCare", específico da integração com a seguradora
Zurich (ver `NumSerieAppleCareDisp`, `ganlib6.prg:11315-11336`, que consulta `FTABAPPLECARE` por
número de série e cancela o vínculo local se a apólice já foi enviada e nunca teve devolução
registrada). **[INFERÊNCIA]** — três tabelas diferentes (`FRSERV`, `FTABAPPLECARE`, e a tabela
`MAT`/`ExisteMat` para elegibilidade do SKU) formam a cadeia AppleCare; não há evidência lida de
reconciliação automática entre elas.

### 1.4 Um produto pode ter múltiplos serviços vinculados?

Sim, sem limite estrutural aparente:
- Mecanismo A: um produto físico pode ter simultaneamente pseudo-produtos `GX`+`MCOD`, `G2`+`MCOD`,
  `G3`+`MCOD` (três faixas de garantia estendida) e `GS`+`MCOD` (seguro) — todos criados na mesma
  passagem por `AdicionaServ` (`ganlib6.prg:5114-5123` para garantia, `5166-5190` para seguro, chamadas
  em sequência na mesma tela).
  independentes.
- Mecanismo B: `PRODSERV` permite N linhas por `CODPRODUTO` (índice por `CODPRODUTO` isolado, ordem 1),
  uma por `CODSERVICO`, cada uma com sua própria janela de vigência — o laço em `ganlib2.prg:919-937`
  itera por todas.

---

## 2. Linha de Produto (`ELINHA`)

`ELINHA` (`NCOD` = chave, `NLINHA` = descrição, `NSIGLA` = sigla curta, `NCLUCRO`/`NLUCRO` =
percentuais de margem, `NFAB` = fabricante associado — estrutura completa em
`data-model/05-catalogo-produtos-cadastros-tecnicos.md`) tem três papéis funcionais confirmados nesta
leitura, além do já documentado em Vendas/PDV/Comissões (margem/comissão por linha):

1. **Agrupamento comercial/relatorial.** Consultas administrativas carregam `ELINHA` inteira para
   grade/combo de seleção (`SELECT NCOD, NLINHA FROM ELINHA ORDER BY NCOD`, presente identicamente em
   pelo menos 8 arquivos: `gan_1.prg:75843,80050`, `gan_23f.prg:14384`, `gan_467.prg:57134`,
   `gan_89.prg:35319`, `gan_supply.prg:1479`, `calcula_otb.prg:193`, `ganlib1.prg:71945` — este
   último filtrando `WHERE NCLUCRO IS NOT NULL`, ou seja, apenas linhas com margem/lucro parametrizado
   entram no cálculo referenciado). **[INFERÊNCIA sobre o propósito exato de cada tela consumidora]**
   — não lidas as telas completas, apenas confirmado o padrão de carga.
2. **Resolução automática de linha para pseudo-produtos de serviço** (ver seção 1.1): as linhas de
   garantia/seguro (`YX`, `Y2`, `Y3`, e a associada a `GS`) são pré-cadastradas com `NSIGLA` igual ao
   prefixo de fabricante do serviço, permitindo que `AdicionaServ` resolva `MAT->MLINHA` sem
   intervenção manual, buscando por essa sigla (ordem 2 de `ELINHA`, confirmada como indexada por
   `NSIGLA` — `lib_bi.prg:2368`, `gan_2.prg:21233-21234`, `gan_1.prg:93238-93297` que lê/reescreve
   `NSIGLA` a partir de uma normalização de texto). Fonte: `ganlib6.prg:7510,7533-7535,7542`.
3. **Manutenção em lote/normalização de `NSIGLA`**: `gan_1.prg:93213-93298` (função não lida
   integralmente, fora do escopo desta leitura) varre `ELINHA` via extração para DBF temporário
   (Oracle) ou direto no alias, comparando a sigla derivada de alguma normalização de texto contra
   `NSIGLA` atual e regravando quando diverge (`Query("UPDATE ELINHA SET NSIGLA = ? WHERE SR_RECNO =
   ?", ...)`), sugerindo que `NSIGLA` já teve inconsistências históricas exigindo correção em massa.
   **[INFERÊNCIA quanto à regra completa de normalização — corpo da função não lido integralmente]**.

Não foi encontrada, nesta leitura, nenhuma regra de negócio que trate `ELINHA` como participante direto
do cálculo fiscal de ICMS (a versão antiga/comentada de `FICM_GRP` tinha um campo `ILINHA` — ver seção
3.4 — mas está desativado desde a revisão `RFS23292`).

---

## 3. Regra Fiscal de Exceção de ICMS por Produto/UF com Vigência

Este é o subdomínio de maior risco de compliance do escopo. Envolve três tabelas em cadeia — **não
duas, como o documento de dados havia mapeado** — e um fluxo de aprovação em duas camadas
independentes (aprovação interna da regra "modelo" + aprovação/aplicação por produto).

### 3.1 As três tabelas e a relação entre elas (achado que corrige o modelo de dados)

- **`FICM_GRP`** (não documentada em `05-catalogo-produtos-cadastros-tecnicos.md` — achado desta
  leitura): tabela de **grupos de exceção fiscal**, com pelo menos `ICOD` (código do grupo) e `IDESC`
  (descrição). É o nível mais alto da hierarquia — um "grupo" agrupa produtos que devem receber o
  mesmo tratamento de ICMS por UF. Tinha um campo `ILINHA` (vínculo direto com linha de produto), hoje
  comentado/desativado (`ganlib6.prg:7332-7335`, comentário explícito: "RFS23292 - REQ06.01 -
  Revisão do cadastro do grupo de exceções do ICMS (Saídas)" removeu a coluna `ILINHA` da tela de
  edição). Fonte: `ganlib6.prg:4151,5801-5805,7330-7406`; `libintegra.prg:10959,10983-10985`.
- **`FICM_DTGRP`** (documentada estruturalmente no outro arquivo): é o cadastro **por grupo** da regra
  fiscal em si — alíquotas, MVA, FCP, base de cálculo — chaveado por `NCOD` (= `FICM_GRP.ICOD`), com
  **vigência explícita** (`NDT_VIGINI`/`NDT_VIGFIM`) e **aprovação** (`NAPROV`, preenchido com o login
  de quem aprovou). Múltiplas linhas por `NCOD` são esperadas: uma por UF (`NUF`), e potencialmente
  várias por UF ao longo do tempo (histórico de mudança de alíquota).
- **`FICM_EXC`**: é a tabela **materializada por produto**, chaveada por `ECOD` (SKU, `MFAB+MCOD`) +
  `EUF`, com um campo adicional `ECODEXC` (não documentado no arquivo de dados) que aponta de volta
  para `FICM_DTGRP.NCOD`/`FICM_GRP.ICOD`. **Não é uma tabela de cadastro manual independente** — é
  **gerada automaticamente** a partir de `FICM_DTGRP`, por produto, toda vez que o grupo de exceção do
  produto muda ou que a regra do grupo é reaprovada. Fonte de todos os três pontos:
  `ganlib3.prg:42309-42470` (funções `CriaFicmporEcadMat`, `AddficmPorEcadMat`,
  `AddFicmPorEcadMatOracle`).

Relação corrigida: `MAT.MCODEXC` / `EFHPROD.HCODEXC` → `FICM_GRP.ICOD` (grupo atribuído ao produto) →
`FICM_DTGRP.NCOD` (regras do grupo, uma por UF/vigência) → materializado em `FICM_EXC.ECOD+EUF`
(snapshot vigente por produto, consultado em tempo real pelas ~111 rotinas de venda/compra/fiscal que
fazem `ficm_exc->(dbseek(...))`, incluindo `emiss_nfcompl.prg`, `calcsubtrib.prg`, `caixa.prg`,
`gera_nota.prg`, `sintegra.prg`, `srf_livros.prg`, entre outras).

### 3.2 Como uma exceção é atribuída a um produto (fluxo humano)

1. Na ficha de homologação do produto (`EFHPROD`), o usuário aciona `IncluialteraGrpExc`
   (`ganlib6.prg:7330-7406`). Se o produto já tem grupo (`EFHPROD->HCODEXC` preenchido), o sistema
   pergunta se deseja **alterar** ou **desvincular** o grupo (`cTipoOper$"AD"`,
   `ganlib6.prg:7346`). Se não tem, o fluxo é sempre inclusão.
2. Para incluir/alterar, o usuário escolhe um grupo em `FICM_GRP` via grid (`DbEdit`,
   `ganlib6.prg:7371`) e confirma. Se já havia outro grupo vinculado, há uma segunda confirmação
   explícita: **"Existe um outro grupo cadastrado para este produto, Trocar?"**
   (`ganlib6.prg:7378`) — se recusada, a operação é abortada sem alteração.
3. `ZeraCondExcICM(nCod)` (`ganlib6.prg:7408-7462`) executa a troca: grava `MAT->MCODEXC` e
   `EFHPROD->HCODEXC` com o novo código de grupo (ou `0` para desvincular) e, criticamente, **reseta o
   status de aprovação fiscal do produto** (`EFHPROD->HAP_F := ""`, `HDTAPROV := CtoD("")`,
   `HLOGAP_F := ""`) — ou seja, mudar o grupo de exceção fiscal de um produto **exige reaprovação da
   ficha de homologação** desse produto. Se o grupo for zerado (desvinculação), todas as linhas de
   `FICM_EXC` daquele `ECOD` são apagadas (`DELETE FROM FICM_EXC WHERE ECOD = ?` no Oracle, ou laço de
   `DbDelete` no DBF — `ganlib6.prg:4436-4450`).
4. `CriaFicmporEcadMat(nVarCod, lViaLibintegra)` (`ganlib3.prg:42309-42417`) então (re)materializa
   `FICM_EXC` para o produto a partir de `FICM_DTGRP`, com o filtro central de vigência+aprovação
   (ver 3.3).
5. Um bloqueio de MDM está presente em pelo menos um ponto do fluxo de criação de garantia/seguro:
   **"MDM ATIVO...^ Inclusao de servicos, somente pelo sistema MDM"** e **"MDM ATIVO...^ Aprovacoes
   somente pelo sistema MDM"** (`ganlib6.prg:5102`, `5266`) — quando a régua `_MDMATIVO` está "SIM", a
   tela do GAN nega a operação e direciona para o sistema MDM externo. **[INFERÊNCIA]**: não ficou
   confirmado, nesta leitura, se esse bloqueio também cobre a troca de grupo de exceção de ICMS
   especificamente (`IncluialteraGrpExc`) ou só a criação de garantia/seguro — a variável
   `lMdmAtivo` aparece declarada dentro de `ZeraCondExcICM` (`ganlib6.prg:7409`) mas seu uso efetivo
   dentro dessa função não foi encontrado no trecho lido, sugerindo que pode ser vestigial ali.

### 3.3 Regra de seleção de vigência — a peça mais sensível para compliance

Dentro de `CriaFicmporEcadMat`, o filtro que decide **quais linhas de `FICM_DTGRP` viram regra ativa**
para o produto é:

```
lRegra := ( ( Date() >= NDT_VIGINI .and. Empty(NDT_VIGFIM) ) .or.
            ( Date() >= NDT_VIGINI .and. Date() <= NDT_VIGFIM ) )
          .and. !Empty(NAPROV)
```

(comentado no código como fruto de correção histórica, "CR3303 - Clécio 09-01-2013" —
`ganlib3.prg:42358-42372`, presente também na variante Oracle como filtro SQL equivalente
`WHERE ncod=? AND naprov IS NOT NULL AND ?>=ndt_vigini AND (ndt_vigfim IS NULL OR ?<=ndt_vigfim)`,
`ganlib3.prg:42329-42332`). Ou seja: **uma regra só é aplicada se tiver sido aprovada (`NAPROV` não
vazio) e se a data de hoje estiver dentro da janela de vigência** (janela aberta se `NDT_VIGFIM` vazio).

**Ponto de risco de compliance identificado — ausência de resolução de conflito entre vigências
sobrepostas para a mesma UF:**
- No ramo não-Oracle (`ganlib3.prg:42354-42388`), o laço percorre **todas** as linhas de
  `FICM_DTGRP` do grupo (`OrdScope` por `NCOD`) e, para cada uma que passar no filtro de vigência
  acima, chama `AddficmPorEcadMat`, que faz **upsert** em `FICM_EXC` chaveado por `ECOD+EUF`
  (`lAtu := FICM_EXC->(dbSeek(EFHPROD->HCOD + FICM_DTGRP->NUF))`, `ganlib3.prg:42374`). Se existirem
  **duas linhas de `FICM_DTGRP` vigentes simultaneamente para o mesmo `NCOD`+`NUF`** (erro de cadastro
  — duas janelas de vigência sobrepostas para a mesma UF, ambas aprovadas), a **última processada na
  ordem física do índice sobrescreve a anterior em `FICM_EXC`**, sem nenhuma regra de "vigência mais
  recente vence" ou "vigência mais específica vence". O resultado final depende da ordem de varredura,
  não de uma prioridade de negócio explícita.
- No ramo Oracle (`ganlib3.prg:42321-42350`), o mesmo problema existe de forma mais sutil: o `SELECT`
  que traz as linhas vigentes de `FICM_DTGRP` faz um `LEFT JOIN` com `FICM_EXC` (`ecod=? AND
  euf=nuf`) buscado **uma única vez, antes do laço de upsert** (`ganlib3.prg:42324-42332`). Se duas
  linhas de `FICM_DTGRP` vigentes tiverem a mesma UF, o `JOIN` devolve a mesma referência de
  `FICM_EXC` (`regexc`) para as duas — a primeira iteração faz `UPDATE` (ou `INSERT`, se não havia
  linha prévia) e grava `hReg:regexc` com o `recno` recém-criado quando era insert
  (`ganlib3.prg:42339-42341`), mas a **segunda linha do laço ainda carrega o `regexc` obtido no
  `SELECT` original** (que pode ter sido vazio se a primeira iteração é quem criou o registro) — nesse
  cenário específico (nenhum `FICM_EXC` pré-existente + duas linhas `FICM_DTGRP` vigentes com mesma
  UF), a segunda iteração tentaria **inserir uma segunda linha em `FICM_EXC` para o mesmo `ECOD+EUF`**
  em vez de atualizar a primeira, potencialmente violando a unicidade lógica da chave (não confirmado
  se há constraint física de unicidade no Oracle) ou deixando duas regras "ativas" para a mesma
  UF/produto simultaneamente. **[INFERÊNCIA de bug baseada em leitura estática do fluxo — recomenda-se
  validação com a equipe fiscal/DBA antes de decidir se este comportamento é intencional, mitigado por
  constraint de banco não visível no código, ou um defeito real]**.
- **Recomendação para a reescrita**: normalizar explicitamente a seleção da regra vigente por
  `NCOD+NUF` com uma prioridade determinística (ex.: `ORDER BY NDT_VIGINI DESC` limitado à primeira
  linha, como já é feito em outro ponto do próprio sistema — ver 3.5) em vez de depender de ordem
  física/última-escrita-vence.

### 3.4 Consulta/visualização das exceções vigentes de um produto

`PopulAviCm(cProd, nCodExc, ...)` (`ganlib6.prg:7464-7505`) monta a lista exibida ao usuário na ficha
de homologação com todas as UFs de `FICM_EXC` para o produto e o `nCodExc` (grupo) informado —
confirma que a chave de negócio real de `FICM_EXC` é **`ECOD + ECODEXC` filtrando por `EUF`
implicitamente na exibição**, não apenas `ECOD+EUF` como o documento de dados havia inferido (a
consulta SQL usa `WHERE ecod=? AND ecodexc=?`, sem `EUF` — todas as UFs do grupo aparecem;
`ganlib6.prg:7471-7472`). Cada linha exibida mostra UF, alíquota ICMS, base de cálculo, número de
portaria, substituição tributária, margem, FECP, tipo de FECP, alíquotas de ICMS/ICMS-ST reduzidas,
usuário responsável e status de aprovação — reforçando que a UF é a granularidade operacional da regra,
mas o agrupamento e a aprovação acontecem no nível do grupo (`NCOD`/`ECODEXC`).

### 3.5 Fonte externa das regras: importação SYSTAX e aprovação em duas etapas (`regrastrib.prg`)

`regrastrib.prg` é uma ferramenta de administração fiscal (menu "REGRAS TRIBUTARIAS - SYSTAX")
completamente separada do fluxo de produto individual descrito acima — opera sobre uma tabela própria
`REGRASTRIB` (DDL documentada em comentário no próprio código, `regrastrib.prg:81-118`), que recebe
regras de ICMS/ICMS-ST/PIS por cenário (UF origem/destino, NCM, produto, CFOP), importadas de um XML de
retorno do serviço externo **Systax** (motor de regras fiscais terceirizado, comum no mercado
brasileiro).

Fluxo:
1. **Importação** (restrita ao usuário `CLAUDIOM`, hardcoded — `regrastrib.prg:177`): lê um XML fixo
   (`cPathXML := "/home4/dev/claudiom/gan2/rfs691/"` mais `ret_systax.txt` — caminho hardcoded de
   ambiente de desenvolvimento, sugerindo rotina não produtizada para uso geral) e insere cada
   combinação cenário×produto×ICMS×ICMS-ST em `REGRASTRIB` com `status="P"` (pendente).
   Há inclusive uma opção interativa para **zerar toda a tabela** antes de reimportar
   (`"Deseja ZERAR os registros do Banco de Dados?"`, `regrastrib.prg:205-210`), também restrita ao
   mesmo usuário.
2. **Aprovação/Rejeição manual** (`RegrasTribAprov`, `regrastrib.prg:77-857`): a área fiscal navega
   pelas regras pendentes/aprovadas/rejeitadas/todas, marca registros e aplica ação em lote
   (`"Deseja aplicar uma acao para os registros MARCADOS?"`). Ao rejeitar, é exigido motivo em até 3
   linhas de texto livre (concatenadas em `rej_motivo`). Ao aprovar, o sistema tenta **auto-aplicar**
   a regra em `FICM_DTGRP` sob uma heurística de texto bastante específica e frágil
   (`regrastrib.prg:731-816`):
   - Só tenta aplicar automaticamance se o campo `apelido` (texto livre digitado por quem cadastrou o
     cenário no Systax) contiver a substring `"COMPRA"`.
   - Depois, testa se `apelido` contém um dos pares UF-UF de uma lista fixa de 9 estados
     (`SP-SP, BA-BA, GO-GO, DF-DF, MG-MG, PE-PE, RJ-RJ, RS-RS, PR-PR` — **hardcoded**,
     `regrastrib.prg:746-755`) — ou seja, a auto-aplicação só cobre operações internas a esses 9
     estados; qualquer outra UF exige tratamento manual não coberto por esta rotina.
   - Depois, exige que `apelido` contenha também `"INDUSTRIA"` **e** `"VAREJISTA"`.
   - Por fim, exige que o registro tenha `icms_st_de_vigencia` (início de vigência do ICMS-ST)
     preenchido.
   - Só se **todas** essas condições de texto-livre baterem, o sistema localiza o `FICM_DTGRP` cujo
     `NCOD` corresponde aos 6 dígitos finais do `cod_produto` do XML (`Val(Right(cCodProd,9,6))`) e
     marca `NAPROV := sen_nome` na **última linha de vigência mais recente** desse grupo — aqui, ao
     contrário do problema descrito em 3.3, há uma tentativa explícita de pegar a mais recente
     (`ORDER BY ndt_vigini DESC ... ROWNUM=1` no Oracle, `ganlib3.prg`-like varredura até a última
     linha no DBF — `regrastrib.prg:788-816`) — mas só grava a aprovação **se** aquela linha tiver
     `NDT_VIGFIM` preenchido (`elseif !Empty(aRet[1,2])` / `If !Empty(ficm_dtgrp->NDT_VIGFIM)`), o que
     é o oposto do padrão "vigência aberta = sem fim" usado no resto do sistema — **comportamento
     assimétrico não documentado, provavelmente para não aprovar automaticamente regras "permanentes"
     sem revisão humana, mas não há comentário confirmando a intenção**. **[INFERÊNCIA quanto à
     intenção; recomenda-se confirmação com a área fiscal]**.
   - Aprovar uma regra em `REGRASTRIB` **não cria nem atualiza `FICM_EXC` diretamente** — apenas marca
     `NAPROV` em `FICM_DTGRP`. A materialização por produto só acontece quando, depois, alguém aciona
     `CriaFicmporEcadMat` (seção 3.1-3.3) para o produto/grupo em questão — ou seja, aprovar uma regra
     Systax não propaga automaticamente para os SKUs até uma segunda ação (manual, via ficha de
     homologação, ou via integração `libintegra.prg`).
3. Esta é uma ferramenta de bastidor de uso restrito (usuário fixo para import/zerar), claramente
   pensada para uma pessoa/rotina específica da área fiscal — não uma tela de operação corporativa
   ampla. **Qualquer reescrita deve tratar a heurística de aprovação automática (item acima) como
   dívida técnica de alto risco, não como especificação a ser replicada literalmente**: ela decide
   aprovação fiscal automática (sem revisão humana da alíquota/MVA em si) baseada em correspondência
   de substring num campo de texto livre.

### 3.6 Sinalização de risco fiscal para a reescrita

- A cadeia `FICM_GRP → FICM_DTGRP → FICM_EXC` é, essencialmente, um sistema de **cache
  derivado**: `FICM_EXC` nunca deveria ser editada diretamente (embora nada no código impeça isso
  fisicamente) — a fonte de verdade é `FICM_DTGRP` + a atribuição de grupo em `MAT.MCODEXC`. Uma
  reescrita deveria modelar isso explicitamente (ex.: `FICM_EXC` como view materializada/projeção, não
  como tabela editável).
- A falta de resolução determinística de conflito de vigência sobreposta (3.3) é o achado mais
  relevante para compliance: alíquota de ICMS aplicada a uma venda pode depender de ordem física de
  registros em vez de regra de negócio.
- A heurística de auto-aprovação por substring de texto livre (3.5) é uma fonte de risco separada e
  específica de uma ferramenta de bastidor — deve ser substituída por um fluxo de aprovação explícito
  campo-a-campo (UF, tipo de operação, natureza) na reescrita, não por parsing de apelido.

---

## 4. Relatório de Inconsistências de Produto (`rel_prod_incon.prg`)

Ferramenta de auditoria cruzada entre três fontes que deveriam estar sincronizadas quanto ao **grupo
de exceção fiscal** (`HCODEXC`/`MCODEXC`, o mesmo campo da seção 3) de cada produto: o cadastro interno
GAN (`MAT`/`ECADMAT` e `EFHPROD`) e uma extração externa do **MDM** (Master Data Management,
sistema corporativo mencionado repetidamente como fonte "de cima" que deveria mandar no GAN — ver
também `docs-claude/business-rules/00-cadastros-indice.md`, achado de validação de CEP também citando
mudança de processo por causa do MDM).

### 4.1 Autenticação e controle de acesso

`rel_prod_incon()` (`rel_prod_incon.prg:11-33`) exige duas camadas: `GanBloqueado()` (trava geral do
sistema) e depois `SessionSecurity():GetAuthentication(1,.T.,,,.F.)` — um objeto de segurança de sessão
central usado em vários pontos do sistema (o mesmo padrão aparece em `regrastrib.prg:64-74`).

### 4.2 Sub-rotina "Inconsistências" — quatro comparações cruzadas

A função `Inconsistencias(cPath)` (`rel_prod_incon.prg:63-329`) pede que um arquivo CSV com a extração
do MDM (`SKU;GRUPO`) seja colocado numa pasta parametrizada pela régua `_PATH_PROD_INATIVAR`, com
mensagens explícitas de instrução na tela:
- **"1.Salve a extracao do MDM na pasta:" + cPath + " (regua:_PATH_PROD_INATIVAR)"**
- **"nome do arquivo no formato <mdm_incons*.csv>"**
- **"arquivo no formato: SKU;GRUPO"**
- **"** a extracao deve ser solicitada ao Sustain via SR **"** — revela que a extração do MDM não é
  self-service; depende de abertura de chamado (SR) para a equipe "Sustain" (sustentação).

Após importar o CSV para um DBF auxiliar (`mdm_aux`, chave `SKU`), o relatório roda **quatro
varreduras de comparação** (`rel_prod_incon.prg:171-304`), cada uma gerando linhas em `mdm_incons`
quando há divergência de `EXCMAT` (grupo em `MAT.MCODEXC`) vs `EXCFIC` (grupo em `EFHPROD.HCODEXC`) vs
`EXCMDM` (grupo no CSV do MDM), ou quando o SKU simplesmente não é encontrado numa das três fontes:
1. **`EFHPROD → MDM/ECADMAT`**: para cada produto na ficha de homologação, verifica se existe no MDM
   e no `ECADMAT`, comparando os três grupos. Mensagens de erro literais concatenadas em `MSG`:
   **":nao encontrado no MDM "** e **":nao encontrado no ecadmat "**.
2. **`MDM → ECADMAT`**: para cada linha do CSV do MDM, verifica se o SKU existe em `MAT` e se o grupo
   bate; se não existir, **":nao encontrado no ecadmat "**.
3. **`ECADMAT → EFHPROD`**: para cada produto em `MAT`, verifica se existe em `EFHPROD` e se o grupo
   bate; se não existir, **":nao encontrado no efhprod "**. Esta etapa tem uma peculiaridade: só
   insere uma linha nova em `mdm_incons` **se ainda não existir uma para aquele SKU** (a etapa 1 pode
   já ter criado); se já existir, apenas atualiza `EXCFIC`/`EXCMAT` na linha existente
   (`rel_prod_incon.prg:291-302`) — comportamento de "merge" parcial entre as quatro passagens, o que
   significa que o relatório final pode ter, para o mesmo SKU, campos preenchidos em momentos
   diferentes da varredura.
4. Note-se que **não há comparação `EFHPROD ↔ MDM` isolada nem verificação de duplicidade dentro de
   cada fonte** — apenas os pares descritos acima.

Ao final, exporta a base de inconsistências para CSV, compacta em ZIP e **envia por e-mail** para o
endereço parametrizado na régua `_MDM_INCON_REL` (`Ger_Email`, `rel_prod_incon.prg:311-315`), com
mensagem de confirmação **"9. E-mail enviado para regua: _MDM_INCON_REL^Processo finalizado"**.

### 4.3 Sub-rotina "Correção" — aplica correções em lote a partir de outro CSV

`Correcao(cPath)` (`rel_prod_incon.prg:331-471`) é uma segunda função, **com controle de acesso
próprio e mais restrito**: checa se `SEN_NOME` está contido na régua `MDM_INCON_USER` (lista de
usuários autorizados) — se não, bloqueia com **"Voce nao tem acesso a essa rotina"**
(`rel_prod_incon.prg:353`). Lê um CSV `mdm_correcao.csv` (mesmo layout `SKU;GRUPO`) e, para cada linha,
**grava diretamente** o novo grupo em `EFHPROD->HCODEXC` e `MAT->MCODEXC` — **sem passar pelo fluxo de
`ZeraCondExcICM`/`CriaFicmporEcadMat` descrito na seção 3.2**, ou seja, **esta correção em massa altera
o grupo de exceção fiscal do produto sem resetar a aprovação da ficha (`HAP_F`/`HDTAPROV`) e sem
regerar `FICM_EXC` automaticamente** (`rel_prod_incon.prg:414-446`). Isso é uma divergência relevante
de comportamento em relação ao caminho "oficial" de troca de grupo (seção 3.2) e deve ser tratada como
um **segundo caminho de escrita para o mesmo dado, com efeitos colaterais diferentes** —
**[ponto de atenção para a reescrita: decidir se a correção em massa deve, no sistema novo, também
disparar a materialização de `FICM_EXC` e a exigência de reaprovação, ou se o comportamento atual
(bypass) é intencional para correções emergenciais]**. Cada linha processada gera um registro de log
(`aErros`, nome mantido do código original embora nem toda linha seja erro) com mensagens como
**"efhprod: registro alterado"**, **"efhprod: registro travado"**, **"efhprod: nao alterado"**,
**"efhprod: SKU nao encontrado"** (e equivalentes para `ecadmat`), exportado para
`mdm_corrigidos.csv`, compactado e enviado por e-mail à régua `_MDM_INCON_COR`.

---

## 5. Monitoramento de Integração de Serviços (`monitor_servicos.prg`)

Tela de consulta (não altera regra de negócio, apenas expõe o status de integração de serviços já
vendidos) para os tipos: Garantia, Seguro Roubo, Seguro e Quebra, Quebra Acidental (consulta
consolidada via `Consulta_Total(cTipoServico)`, parâmetro `"G"/"S"/"Q"/"V"`), Por Certificado
(`Consulta_Por_Certificado`) e Instalação (`Consulta_Instalacao`, já descrita na seção 1.1).

### 5.1 Máquina de estados do envio à seguradora

Os status possíveis de um certificado de garantia/seguro, resolvidos por `GetStatusServico(cStatus)`
(`monitor_servicos.prg:801-815`) contra constantes definidas em `statusservico.ch` (não lido — fora do
escopo dos `.prg` designados, mas os valores literais usados confirmam o vocabulário):
`STATUS_SERVICO_PENDENTE` ("Nao Enviado"), `STATUS_SERVICO_ENVIADO` ("Enviado"),
`STATUS_SERVICO_ACEITO` ("Aceito"), `STATUS_SERVICO_REENVIADO` ("Reenviado"),
`STATUS_SERVICO_CANCELADO` ("Cancelado"), `STATUS_SERVICO_SINISTRADO` ("Sinistrado"),
`STATUS_SERVICO_REJEITADO` ("Rejeitado"), qualquer outro valor exibido como "Sem Status".

Regra de classificação agregada (`monitor_servicos.prg:447-451`, replicada em duas variantes de leitura
— via tabela `FRSERV` Oracle com `QueryH`, e via DBF legado com `DbSeek` sequencial, ambas mantendo a
mesma regra):
- **Aceito/finalizado** = status em `{ACEITO, CANCELADO, SINISTRADO}` — os três são tratados como
  estados terminais "resolvidos" para fins de contagem de "Qtd.Aceito", mesmo sendo semanticamente
  diferentes (aceito pela seguradora, cancelado, ou sinistrado/indenizado).
- **Enviado** = qualquer status diferente de `PENDENTE` e não vazio.
- **Pendente** = total menos enviados, com um ajuste adicional: certificados cuja nota fiscal é do tipo
  `"VF"` (venda futura) ou `"MF"` (movimento futuro não fiscal) são **excluídos da contagem de
  pendentes** (`monitor_servicos.prg:705-709`, comentário `RFS36835 - REQ.01`), refletindo a regra de
  que vendas futuras ainda não faturadas não devem contar como integração de seguro/garantia atrasada.
- **Motivo de rejeição** é sempre resolvido buscando o **último** registro de log com aquele status
  para o certificado (`ORDER BY DATA DESC, SR_RECNO DESC ... WHERE ROWNUM<2`), e a checagem de motivo
  de rejeição é pulada inteiramente se o status atual já for um dos três estados terminais acima —
  ou seja, o motivo de rejeição histórico não é mostrado para um certificado já aceito/cancelado/
  sinistrado, mesmo que tenha sido rejeitado e reenviado antes de chegar a esse estado final.
- **Tipo de nota fiscal** (`VM`=venda mercadoria normal / `VF`=venda futura / `MF`=movimento futuro não
  fiscal / `RM`=código legado marcado como "a descartar" pelo comentário `RFS36835 - REQ.01 -
  (Descartar)`) é resolvido comparando o número do pedido com o número da nota
  (`Val(Right(Str(GPED,7),6)) == GNF`) para decidir se é venda futura/não-fiscal via
  `EhMovFuturaNaoFiscal(GCLI,GTAB)`, ou buscando o documento em `FRSAID` para pegar `STIPDOC`
  diretamente; se nada for encontrado, assume `"VM"` por default.

### 5.2 Consulta por certificado — regra de prefixo

Ao exibir o "número do bilhete" de um certificado, a tela usa `GetCertBilhete` apenas quando o
certificado é do tipo Garantia (`GSERV=="G"`) **e** não começa com o prefixo `"11"`
(`monitor_servicos.prg:441-445,553-557`); caso contrário, exibe o próprio código do certificado como
bilhete. Da mesma forma, na tela de detalhe, bilhetes só são mostrados para certificados cujo prefixo
**não** esteja em `{"11","33","55","77"}` (`monitor_servicos.prg:1017`) — sugerindo que esses quatro
prefixos identificam um tipo de serviço (provavelmente seguro, por oposição a garantia) cujo
"certificado" já é, ele mesmo, o identificador externo, sem bilhete separado. **[INFERÊNCIA quanto ao
significado exato dos prefixos 11/33/55/77 — não confirmado no texto lido; recomenda-se checar
`statusservico.ch` ou tabela de tipos de serviço para a semântica completa]**.

---

## 6. Atualização em Lote de Preço/Custo de Serviços (`altprserv.prg`)

Rotina batch (sem interação de tela — roda via `Main(cProcesso, cTabela, cReproc)` chamada por job)
com quatro modos (`cProcesso`): `LMI`, `CUSTO`, `IMPORTACAO`, `PRECO`.

- **`IMPORTACAO`**: lê um CSV de layout fixo (código, categoria, tipo, custo/preço para GX/G2/G3, LMI,
  descrição) e recria do zero um DBF local `ALTPRSERV`, enriquecendo cada linha com a descrição do
  produto vinda de `MAT` (ou o texto sentinela **"PRODUTO NAO CADASTRADO"** quando o SKU não existe —
  esse sentinela é depois usado em **todos os outros três modos** como filtro para pular a linha, ou
  seja, um produto não cadastrado em `MAT` nunca tem seu custo/preço de serviço atualizado, apenas fica
  registrado no CSV importado). Ao final, copia o DBF para o Oracle via `COPY TO ALTPRSERV VIA
  'SQLRDD'`.
- **`LMI`** ("valor de referência"/limite mínimo de indenização, provavelmente): para cada linha não
  marcada como produto não cadastrado, e cujo prefixo de 2 letras **não** esteja na régua
  `_servicos` (ou seja, produtos "normais", não os próprios pseudo-produtos de serviço), insere um
  registro em `serv_ref` (`cod_prod, valor_ref, data, hora, login, tipo='A'`) — o comentário do próprio
  código avisa explicitamente: **"trecho obtido da funcao AdicionaValorRefServ(), qualquer atualizacao
  desta dever ser replicado aqui"** (`altprserv.prg:205`), evidenciando duplicação de lógica de negócio
  entre duas rotinas que precisa ser mantida manualmente sincronizada — risco de manutenção clássico
  (a versão "oficial" `AdicionaValorRefServ()` está comentada/desativada nesta chamada, linha 201).
- **`PRECO`**: atualiza a tabela de preços `FTABPR` para os três produtos de garantia (`GX`, `G2`,
  `G3`) de cada linha, buscando por `cTabela+cRua+cServ+CODIGO` (onde `cRua` é sempre `"00"` — o laço
  `For xx := 1 To 1` deixa código morto para as ruas `"75"/"76"/"77"` que nunca são alcançadas, já que
  o laço só executa uma vez — **[possível resquício de funcionalidade desativada/dead code]**). Se o
  novo preço é zero ou negativo, o registro correspondente em `FTABPR` é **deletado**; caso contrário
  é criado ou atualizado, sempre com taxas de juros fixas hardcoded (`BJUR_Q1=10, BJUR_P1=1.49,
  BJUR_Q2=10, BJUR_P2=1.49`) e forma de pagamento fixa (`BCPG="75"`). Suporta reprocessamento seletivo
  (`lReproc`) que filtra do universo de `ALTPRSERV` apenas os SKUs que **não** tiveram um log de
  processamento bem-sucedido (`LOG_ALTPRSERV` com `FIM IS NOT NULL`) já hoje, para a mesma tabela.
- **`CUSTO`**: atualiza custo de reposição (`MREPS`, `MVPREP`, `MCR_BNF`, `MCRAVP_BNF`, `MCRJUR_BNF`)
  do pseudo-produto de garantia; se o `MAT` ainda não existir para aquele serviço, **cria-o do zero**
  com os mesmos valores default hardcoded já vistos em `AdicionaServ` (dimensões=1, `MUNV/MUNC="PC"`,
  `MTABFOR=1`, `MPROD="GX"` sempre — mesmo para `G2`/`G3`). Este é o segundo ponto de criação de
  pseudo-produtos de garantia (o primeiro é `AdicionaServ`), com **lógica praticamente duplicada mas
  não idêntica** (aqui `MLINHA` é sempre um literal fixo `"YX"/"Y2"/"Y3"`; em `AdicionaServ` é resolvido
  dinamicamente via `ELINHA->NSIGLA`) — **[divergência de implementação entre dois pontos que fazem a
  mesma coisa; sinalizar para decisão de unificação na reescrita]**.
- Todos os quatro modos gravam log de execução em `LOG_ALTPRSERV` via `LogProc()`
  (`altprserv.prg:542-571`), com início/fim e, no caso de `PRECO`, também a tabela e SKU processados —
  usado pelo próprio modo `PRECO` para o reprocessamento seletivo acima.

---

## 7. `ter_cpf.prg` — fora do escopo funcional deste domínio; rotina desativada

Diferentemente do que o nome do arquivo poderia sugerir dentro deste levantamento, `ter_cpf.prg`
**não trata de produto, serviço, linha ou ICMS**. É uma ferramenta de correção manual de campos de
pedidos de e-commerce (`TERRAINHD`: CPF, RG, nome, cidade, UF, CEP do cliente), e está **desativada em
produção**: a segunda linha executável do programa já interrompe qualquer execução com

> **"Funcao bloqueada.^Acessar o cadastro de transacionadores (GAN 1) para efetuar
> alteracoes.^Duvidas procure a equipe de cadastros."**

(`ter_cpf.prg:17-18`, seguido de `Return` incondicional — todo o restante do arquivo, incluindo a
correção em massa de "ISENTO"→"ISENTA" em RG e a tela de edição campo a campo, é código morto
inalcançável desde que esse bloqueio foi introduzido). Não há vínculo com produto-serviço, linha ou
regra fiscal. Documentado aqui apenas por ter sido incluído no escopo de leitura solicitado — **nenhuma
regra de negócio deste arquivo deve ser portada**, exceto possivelmente o padrão de mensagem de
descontinuação, caso a equipe de negócio confirme que o GAN 1 (outra tela, fora do escopo lido) é de
fato o substituto vigente.

---

## 8. Lista de mensagens literais de erro/alerta citadas (para paridade de UX na reescrita)

| Mensagem | Fonte | Contexto |
|---|---|---|
| "Funcao bloqueada.^Acessar o cadastro de transacionadores (GAN 1) para efetuar alteracoes.^Duvidas procure a equipe de cadastros." | ter_cpf.prg:17 | Rotina desativada |
| "CPF inexistente liberado no cadastro do GAN" | ter_cpf.prg:83 | Limpeza de cadastro órfão (código morto) |
| "Codigo nao encontrado" | monitor_servicos.prg:1147 | Produto não achado em MAT (consulta instalação) |
| "Alteracao realizada com sucesso." | monitor_servicos.prg:1175 | Confirmação de habilitar/desabilitar elegibilidade instalação |
| "Bilhete "+cCertificado+" nao encontrado!" | monitor_servicos.prg:138 | Consulta por certificado |
| "Certificado "+cCertif_Loc+" nao encontrado!" | monitor_servicos.prg:150 | idem |
| "Nenhum registro de log encontrado!" | monitor_servicos.prg:167 | idem |
| "A Data deve ser preenchida!" | monitor_servicos.prg:305 | Consulta total, validação de período |
| "Data Inicial esta maior que a data final!" | monitor_servicos.prg:308 | idem |
| "Permitindo informar o periodo de no maximo 60 dias!" | monitor_servicos.prg:311 | idem (limite de 60 dias) |
| "Nao encontrado registros no periodo informado!" | monitor_servicos.prg:574 | idem |
| "Voce nao tem acesso a essa rotina" | rel_prod_incon.prg:353 | Controle de acesso à correção MDM (régua MDM_INCON_USER) |
| "Layout do arquivo incorreto!" | rel_prod_incon.prg:117,376 | Validação de CSV de importação MDM |
| ":nao encontrado no MDM " / ":nao encontrado no ecadmat " / ":nao encontrado no efhprod " | rel_prod_incon.prg (várias) | Mensagens compostas de inconsistência cruzada |
| "9. E-mail enviado para regua: _MDM_INCON_REL^Processo finalizado" | rel_prod_incon.prg:315 | Fim do relatório de inconsistências |
| "5. E-mail enviado para regua: _MDM_INCON_COR^Processo finalizado" | rel_prod_incon.prg:455 | Fim da correção em massa |
| "ATENCAO !! Grupo " + cod + " nao localizado !!" | regrastrib.prg:795,807 | Auto-aprovação Systax não encontra FICM_DTGRP correspondente |
| "Deseja aplicar uma acao para os registros MARCADOS?" | regrastrib.prg:700 | Confirmação de ação em lote (aprovar/rejeitar) |
| "Responda: [A]provar ou [R]ejeitar ?" | regrastrib.prg:712 | idem |
| "Nao e possivel incluir/modificar a ficha sem definir a^categoria da seguradora!" | ganlib6.prg:5136,5176 | Categoria de garantia/seguro obrigatória |
| "Existe um outro grupo cadastrado para este produto, Trocar?" | ganlib6.prg:7378 | Troca de grupo de exceção ICMS |
| "MDM ATIVO...^ Inclusao de servicos, somente pelo sistema MDM" | ganlib6.prg:5102 | Bloqueio MDM na criação de garantia/seguro |
| "MDM ATIVO...^ Aprovacoes somente pelo sistema MDM" | ganlib6.prg:5266 | Bloqueio MDM na aprovação de ficha |
| "PRODUTO NAO CADASTRADO" | altprserv.prg:167 | Sentinela de SKU inexistente em MAT (não é alerta de tela, mas valor persistido) |

---

## 9. Pontos que exigem validação humana antes de virar código (resumo consolidado)

1. **[RISCO FISCAL/COMPLIANCE]** Ausência de regra determinística de desempate quando duas linhas de
   `FICM_DTGRP` estão simultaneamente vigentes e aprovadas para o mesmo grupo+UF — a alíquota aplicada
   hoje pode depender de ordem física de gravação em disco, não de uma regra de negócio (seção 3.3).
   Validar com a área fiscal qual deveria ser a prioridade correta (mais recente? mais específica?) e
   se já ocorreram casos reais de sobreposição em produção.
2. **[RISCO FISCAL/COMPLIANCE]** Heurística de auto-aprovação de regra tributária por correspondência
   de substring em campo de texto livre (`apelido` contendo "COMPRA"+UF-UF+"INDUSTRIA"+"VAREJISTA"),
   sem revisão humana da alíquota/MVA em si (seção 3.5). Confirmar se ainda está em uso e, se sim, se é
   aceitável continuar aprovando fiscal automaticamente dessa forma no sistema novo.
3. **[BUG PROVÁVEL]** `PreencherCheckList`, ramo Oracle: filtro de vigência de `PRODSERV` usa
   parâmetros de um alias não posicionado em vez da data de entrega real do pedido — o próprio código
   deixa evidência da versão correta comentada (seção 1.2, item 5). Precisa de correção e confirmação
   de qual é o comportamento correto antes de portar.
4. **[DIVERGÊNCIA DE CAMINHO DE ESCRITA]** A correção em massa via MDM (`rel_prod_incon.prg` →
   `Correcao()`) altera `MAT.MCODEXC`/`EFHPROD.HCODEXC` diretamente, sem passar pelo fluxo padrão
   (`ZeraCondExcICM`/`CriaFicmporEcadMat`) que reseta aprovação e regenera `FICM_EXC` (seção 4.3).
   Decidir se isso é intencional (correção emergencial fora do fluxo de aprovação) ou lacuna a corrigir.
5. **[DUPLICAÇÃO DE LÓGICA]** Criação de pseudo-produtos de garantia (`MAT` com `MFAB=GX/G2/G3`)
   existe em dois lugares com pequenas diferenças (`AdicionaServ` em `ganlib6.prg` resolve `MLINHA`
   dinamicamente; `AtualizaCusto` em `altprserv.prg` usa linha fixa "YX"/"Y2"/"Y3") — unificar na
   reescrita (seção 6).
6. **[MECANISMOS PARALELOS PARA O MESMO CONCEITO]** "Produto elegível a este serviço" tem pelo menos
   quatro implementações diferentes dependendo do tipo de serviço: existência de `MAT` (garantia/
   seguro/AppleCare), flag dinâmico `M<tipo>`/`P<tipo>` (instalação/suporte digital), tabela dedicada
   `ELEGIBILIDADE_POSA_VIRTUAL` (POSA) e vigência em `PRODSERV` (entrega/instalação por pedido) —
   seção 1. Uma reescrita deveria avaliar se esses conceitos devem convergir para um único modelo de
   elegibilidade ou permanecer deliberadamente separados por linha de negócio.
7. **[REGRA COM ORIGEM INCERTA]** Significado exato dos prefixos de certificado `"11"/"33"/"55"/"77"`
   usados para decidir exibição de bilhete (seção 5.2) — não confirmado no código lido.
8. **[FORA DE ESCOPO / CÓDIGO MORTO]** `ter_cpf.prg` está desativado; nenhuma regra sua deve ser
   portada sem confirmação explícita do time de negócio (seção 7).
