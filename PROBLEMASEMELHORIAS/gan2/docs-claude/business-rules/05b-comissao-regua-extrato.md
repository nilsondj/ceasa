# Fase 2 — Regras de Negócio: Comissão de Vendedor, Régua de Parâmetros e Extrato

> Reconstrução funcional do motor de comissionamento de vendedores/gerentes do GAN e do mecanismo
> transversal de parâmetros "Régua", a partir da leitura do corpo real das funções (não apenas
> `ALIAS->CAMPO`). Cobre o mesmo domínio já mapeado em dados na Fase 1
> ([data-model/09-vendas-comissoes-metas-pdv-tef.md](../data-model/09-vendas-comissoes-metas-pdv-tef.md)),
> em particular as tabelas `FFL_COMIS`, `EXTRVEND` e `GANREGUA`.
>
> **Método**: leitura integral de `gan_regua.prg` (1.205 linhas), `cria_regua_tabflife.prg` (54
> linhas), `regua_libaltjurprod.prg` (81 linhas), `rel_gmr.prg` (301 linhas) e `reenv_credlc.prg`
> (395 linhas). Leitura quase integral (por blocos de 200-700 linhas, ~95% do arquivo) de
> `ger_extrvend.prg` (4.126 linhas — a rotina batch que gera o extrato/comissão de vendedores) e
> leitura dirigida (funções-chave lidas por completo, o restante por varredura de cabeçalhos) de
> `limite_pedido.prg` (3.211 linhas), `bl_rotinas.prg` (2.777 linhas), `painel_ocorren.prg` e
> `monitor_tac.prg`. Para `ganlib1-6.prg` (60-90 mil linhas cada, não lidas por inteiro):
> `grep -nE "^(STATIC )?FUNCTION "` seguido de filtro por `comis|regua|extrvend`, e leitura completa
> do corpo das ~20 funções candidatas mais relevantes (`ComisProd`, `calculaComissaoGerente`,
> `AnalisaPoliticaRemuneracao`, `comissaoProdOuro`, `is_acessorio`, `Busca_Comissao_BL`,
> `LancaDevComisGer`, `MarketPlace_ComissPerc`, `MarketPlace_comissao_mista`, `IsReguaSIM`,
> `novaComissaoAtiva`, e as funções de "Comissão Mista"/M1 em `lib_m1.prg`, arquivo encontrado por
> busca cruzada a partir das chamadas em `ger_extrvend.prg`).
>
> Toda regra cita `arquivo.prg:linha` ou nome de função. **[INFERÊNCIA]** marca dedução sem
> confirmação explícita no código-fonte lido.

---

## Visão geral: como as peças se encaixam

O comissionamento de vendedores no GAN não é uma fórmula única — é um **motor de regras
condicionais**, majoritariamente parametrizado pela "régua" (`GANREGUA`), que se ramifica por tipo
de produto/serviço, canal de venda, cargo do vendedor e campanhas vigentes por data. As peças
principais:

1. **`Regua("_chave")`** (`gan_regua.prg`) — mecanismo central de parâmetros chave/valor, usado por
   virtualmente todas as regras de comissão para decidir prefixos de produto elegíveis, percentuais
   e listas de autorização.
2. **`ComisProd()`** (`ganlib2.prg:56133`) — tabela de decisão que define o **percentual/valor base
   de comissão por tipo de serviço** (instalação, garantia, seguro, automação, suporte digital etc.).
3. **`ger_extrvend.prg`** — rotina batch (roda via CRON, diária) que **apura e grava** cada evento
   comissionável (venda, devolução, serviço, cancelamento, habilitação de celular, comissão cruzada
   Fast Life, comissão de lista de casamento, Marketplace, acréscimo de "comissão mista") na tabela
   `EXTRVEND`, através da função central `GravaExtrato()`.
4. **"Comissão Mista"** (`lib_m1.prg`) — regime alternativo de comissionamento por percentual
   variável conforme categoria de produto (produto/acessório/serviço/habilitação), aplicável a
   vendedores de cargo específico, com um **acréscimo adicional** quando o faturamento do vendedor
   no ciclo (dia 24 a 23 do mês seguinte) ultrapassa um teto configurado.
5. **"Política de Remuneração" / comissão de gerente** (`ganlib5.prg`, função
   `AnalisaPoliticaRemuneracao`) — bônus adicional pago a **gerentes de loja** (não ao vendedor)
   quando a venda inclui acessórios e/ou serviços anexados acima do preço mínimo autorizado
   ("fixar"), somado a comissão de produto "ouro" (campanha).
6. **`GANREGUA`** é o denominador comum: praticamente toda regra de elegibilidade, percentual ou
   teto é lida de uma chave de régua, não hardcoded — exceto uma dúzia de percentuais fixos que
   permanecem literalmente no código-fonte (documentados abaixo com sua fonte exata).

---

## O mecanismo "Régua" (`GANREGUA`)

### Modelo de armazenamento e API

A tabela `GANREGUA` é um parâmetro do tipo chave/valor onde uma mesma chave (`RVAR`, `PadR(...,20)`)
pode ter **múltiplos registros** (`RVALOR`) — ou seja, cada régua é conceitualmente uma **lista de
valores**, não um escalar. A API pública é a função `Regua(pRegua, lComUnderline, lRetornaArray)`
(`gan_regua.prg:28-147`):

- **Concatenação em string** (comportamento default, `lRetornaArray=.f.`): os múltiplos `RVALOR` são
  concatenados com um separador entre eles — `"_"` por padrão, ou espaço (`" "`) para as reguas
  especiais `_TRSUF` e `_XTB` (`gan_regua.prg:54-59`). Isso explica o padrão onipresente
  `At(prefixo, regua("_algumacoisa")) > 0` para testar pertencimento a uma lista de prefixos de
  produto.
- **Retorno como array** (`lRetornaArray=.t.`, adicionado em 2017 — "Bruno Pereira - Projeto
  CheckOut Fase 3"): retorna o array bruto de valores, sem concatenação.
- **`lComUnderline=.f.`**: retira o separador entre valores (usado nas reguas "especiais" listadas
  abaixo, cujo conteúdo não deve ser tratado como lista de tokens separados por `_`, e sim como uma
  string única).

Fonte: `gan_regua.prg:28-147`.

### Origem do dado: DBF legado vs. Oracle

A função verifica `GetReguaOracle()` para decidir a fonte:

- **Oracle** (produção atual): `Query("SELECT RVALOR FROM GANREGUA WHERE RVAR = ? ORDER BY RVALOR", ...)` via conexão de banco 2 (`gan_regua.prg:80-92`).
- **DBF legado** (fallback): abre a tabela `ganregua` localmente, `DbSetOrder(1)` (ordem por `RVAR`),
  `DbSeek` e varre sequencialmente enquanto `Alltrim(rvar) == Alltrim(pRegua)`, empilhando cada
  `RVALOR` em array (`gan_regua.prg:94-108`).

Ambos os caminhos alimentam o **mesmo cache em memória** ao final (ver próxima seção). **[INFERÊNCIA]**
como a maioria das rotinas do sistema já usa `IsTableOracle(...)`, o caminho DBF é resíduo legado
mantido por segurança/compatibilidade, não o caminho ativo em produção.

Fonte: `gan_regua.prg:79-116`.

### Cache em memória (sem TTL por padrão)

Cada valor de régua consultado é armazenado numa hash estática de processo,
`aHashGanRegua[pRegua] := {"VALOR": aRegua, "TEMPO": Seconds()}` (`gan_regua.prg:112-115`). Isso
significa que **dentro de uma mesma execução/sessão do programa**, uma régua só é lida do banco uma
vez; chamadas subsequentes usam o array em cache indefinidamente — não há expiração automática por
tempo dentro de `Regua()` puro. A única forma de forçar renovação dentro do processo é:

- **`ReguaTimeOut(pRegua, lComUnderline, nTempoEmSegundos, lRetornaArray)`** (`gan_regua.prg:150-200`)
  — variante que aceita uma ou várias reguas (array), compara `Seconds() - TEMPO` armazenado contra
  um timeout (parâmetro explícito ou, por default, o valor da própria régua `_REGUA_TIMEOUT`),
  remove a(s) chave(s) do cache se vencido, e então chama `Regua()` normalmente para recarregar.
  Curiosamente, se `pRegua` for um **array** de nomes de régua, a função só invalida o cache — não
  chama `Regua()` de volta para recarregar cada uma (linha 195: `If Valtype(pRegua)<>"A"`), o que
  **[INFERÊNCIA]** parece ser um efeito colateral intencional (pré-aquecer o cache antes de uma
  leitura em lote via `MontaAllRegua()`) ou uma lacuna funcional não documentada — merece validação
  humana antes de portar para Java.
- **`F_Grava_Valor_Regua(cVariavel, aValores)`** (`gan_regua.prg:831-875`) — rotina de escrita:
  apaga todos os registros existentes daquela `RVAR` em **duas tabelas em paralelo**, `GANREGUA` e
  `GREGUA` (ambas, sugerindo uma réplica/tabela espelho legada — **[INFERÊNCIA]** possivelmente uma
  cópia de sincronismo entre bases, não documentada), grava os novos valores em ambas via
  `add_rec`/`DbCommit`, e então **remove a chave do cache em memória** (`HDel`) para forçar releitura
  na próxima chamada de `Regua()`. Não há mecanismo de invalidação de cache **entre processos** —
  cada processo xHarbour mantém seu próprio cache isolado; uma alteração de régua feita por um
  usuário só é vista por outros processos já em execução após reinício (ou timeout, se usarem
  `ReguaTimeOut`).

Fonte: `gan_regua.prg:150-200, 831-875`.

### Reguas "especiais" (sem separador `_`)

`ReguaEspecial()` (`gan_regua.prg:796-811`) desativa o separador `_` (retorna a string concatenada
sem underline) para as chaves: `_CDRJ`, `_CDPE`, `_CDSP`, `_FILESTREG`, `_TRSUF`, `_ASSCOML`,
`_XTB`, `_RUA`, `_GREGIONAL`. Estas reguas guardam um valor semântico único (ex.: código de filial
CD) e não uma lista de tokens.

Há ainda três reguas com **valor calculado em código-fonte, não lido do banco** — funcionam como
"reguas virtuais" hardcoded (`gan_regua.prg:66-77`):
- `_ASSCOML` → `" " + montagrp("ASS_COML") + "_"` (grupo de usuários "assistente comercial").
- `_RUA` → literal fixo `"ACEFGHJKNORUXWYZ"` (letras usadas como identificador de rua/corredor de
  armazém — **[INFERÊNCIA]**).
- `_GREGIONAL` → `montagrp("GTE.REGION") + montagrp("GTE.GER.OP")` (união dos grupos de usuários
  "gerente regional" e "gerente geral de operações").
- `_GGERALOPER` → `montagrp("GTE.GER.OP")`.

Isso significa que, para essas quatro chaves específicas, **não existe registro correspondente em
`GANREGUA`** — reimplementações Java devem tratá-las como constantes/grupos de segurança derivados,
não como lookups de tabela.

Fonte: `gan_regua.prg:66-77, 796-811`.

### Carga em lote (`MontaAllRegua` / `ErrorRegua`)

Padrão de otimização para telas/relatórios que usam dezenas de reguas: `ErrorRegua(cRegua)`
(`gan_regua.prg:737-739`) apenas registra o **nome** da régua numa hash `hReguaError`, sem carregar
valor; depois, uma chamada a `MontaAllRegua()` (`gan_regua.prg:742-794`) monta uma **única** query
Oracle `SELECT RVAR, RVALOR FROM GANREGUA WHERE RVAR IN (...)` para todas as chaves pendentes de uma
vez, popula o cache em memória **e** cria variáveis de memória públicas (`__mvPublic`/`__mvPut`) com
o mesmo nome da régua (sem o `_` inicial tratado como parte do nome de variável Clipper) — um
padrão de "pré-carregar variáveis globais equivalentes à régua" que só faz sentido no paradigma
procedural do xHarbour (`MEMVAR`), sem equivalente direto em Java; na reimplementação, isso deve
virar apenas "cache aquecido em lote", sem a parte de variáveis globais.

Fonte: `gan_regua.prg:737-794`.

### Empresa/filial: régua é global, não segmentada nativamente

A tabela `GANREGUA` **não tem coluna de empresa nem filial** — é uma chave/valor puramente por
`RVAR`. Quando uma regra precisa variar por filial, o **valor** da régua costuma ser uma lista de
códigos de filial (ex.: `_filrj`, `_filpr`, `_filmg`, `_filgo`, `_filba`, `_filrs`, `_filpe`,
`_filsc`, `_files`, `_cdpb`, `_filce` — todas vistas em `NomeTipoTransportadora()`,
`gan_regua.prg:369-425`, cada uma contendo os códigos de filial pertencentes àquela UF/regional) e o
código chama `myat(cFilial, regua("_filXX")) > 0` para testar pertencimento. Ou seja, **a
segmentação por filial é uma convenção de uso, não um recurso estrutural da tabela** — cabe à
reimplementação decidir se replica esse padrão (uma linha por filial, chave prefixada) ou normaliza
para uma tabela `regua_filial` própria.

Fonte: `gan_regua.prg:369-425` e uso onipresente de `myat(cFilial, regua("_fil..."))` em todo o
código-fonte.

### Utilitários de leitura direcionados a SQL

- **`regua_montaQuery(cRegua)`** (`gan_regua.prg:1198-1199`) — gera um sub-`SELECT` parametrizado
  (`(SELECT TRIM(RVALOR) FROM GANREGUA WHERE RVAR = '<cRegua>' AND TRIM(RVALOR) IS NOT NULL)`) para
  ser embutido em cláusulas `IN`/`NOT IN` de outras queries Oracle, evitando ler a régua para o
  Clipper e depois montar a lista manualmente.
- **`InconsAjuste(cUsuario)`** (`gan_regua.prg:1202-1205`) — exemplo de régua usada como **flag por
  usuário**: `!EMPTY(Query("... WHERE rvar='_INCONS_ECOMMERCE' AND rvalor=?", {cUsuario}))` — o
  valor da régua, nesse caso, é literalmente o nome do usuário autorizado, um padrão recorrente
  (grupos de autorização codificados como lista de logins dentro do valor da régua, ex.:
  `_limite_ped_master`, `_rh_cfg_tac`, `_desenv`, vistos em `limite_pedido.prg` e `monitor_tac.prg`).
- **`ReguaAr(cGrupo)`** (`gan_regua.prg:877-891`) — variante simplificada que sempre retorna array
  (equivalente a `Regua(..., , .t.)` mas sem passar pelo cache em memória — lê direto do Oracle a
  cada chamada).

Fonte: `gan_regua.prg:877-891, 1198-1205`.

### Scripts de manutenção de régua (exemplos de escrita)

`cria_regua_tabflife.prg` e `regua_libaltjurprod.prg` são scripts **one-shot** (rodados manualmente
uma vez, não agendados) que ilustram o padrão de escrita direta na tabela, sem passar por
`F_Grava_Valor_Regua`:

- **`cria_regua_tabflife.prg`** (lido por inteiro) — insere `_TABFASTLIFE = {"FL","F7"}` (códigos de
  tabela de venda do canal Fast Life) e `_EMAIL_PEDFLIFEARQT = {"produtos"}` (lista de destinatários
  de e-mail). Grava em **duas tabelas simultaneamente**, `ganregua` e `gregua`
  (`cria_regua_tabflife.prg:39-47`), confirmando a existência da tabela espelho `GREGUA` já suspeitada
  em `F_Grava_Valor_Regua`. Antes de gravar, verifica duplicidade com `DbSeek` da chave completa
  (`RVAR` + `RVALOR`, cada um `PadR` para 20 posições) em **ambas** as tabelas, e avisa via `aviso()`
  se o par já existir — não há tratamento de erro/rollback caso a gravação em uma tabela funcione e
  na outra falhe (as duas operações não estão dentro de uma transação).
- **`regua_libaltjurprod.prg`** (lido por inteiro) — insere uma lista de usuários (`CINTIA`, `JOAOM`,
  `REGIS`, `RODRIGON`, `GLAUCE`, `APOLOMA`, `CAMILAB`) na régua `_LIBALTJURPROD92` (liberação para
  alterar juros de produto na tabela "92" — provavelmente tabela de venda do site/e-commerce) e uma
  lista de filiais (`02`,`18`,`39`,`55`,`60`,`61`,`66`,`67`) na régua `_FILBASEUF` (filiais-base por
  UF para fins de precificação regional — **[INFERÊNCIA]**). Mesmo padrão de gravação dupla
  `ganregua`/`gregua` e checagem de duplicidade via `MyAt(...)` sobre o resultado de `Regua(...)`.

Ambos os scripts confirmam que a tabela `GANREGUA` (Oracle) tem uma **gêmea `GREGUA`** mantida em
paralelo por convenção manual do time de desenvolvimento, não por trigger/replicação automática —
ponto de atenção para a reimplementação: **não portar as duas tabelas**, apenas confirmar com o time
de negócio se `GREGUA` ainda é lida por algum processo ativo antes de descartá-la.

Fonte: `cria_regua_tabflife.prg` (arquivo completo), `regua_libaltjurprod.prg` (arquivo completo).

### Mensagem de erro exata

Quando `Regua()` recebe um nome de régua desconhecido e o array retornado degenera para um valor
lógico (`Valtype(cRetRegua)=="L"`), a tela xHarbour exibe, literalmente:

> "A regua AAAAAAAAAA esta retornando conteudo indevido, ou nao esta cadastrada na funcao REGUA.
> Comunique o Suporte Tecnico de TI"

(`gan_regua.prg:130-143`) — seguida de `close all` e `break`, ou seja, **a aplicação inteira é
encerrada** quando uma régua não configurada é solicitada dentro de um contexto interativo. Isso é
um sinal forte de que, na reimplementação Java, chaves de régua ausentes devem ser tratadas como
erro de configuração fatal (fail-fast), não como "assume vazio e continua".

---

## Extrato do Vendedor (`EXTRVEND`) — `ger_extrvend.prg`

### Visão geral do job

`ger_extrvend.prg` é um programa batch (`Function main(cViaAutom, cDataIniParm, cDataFimParm)`,
`ger_extrvend.prg:11`) que roda **diariamente via CRON** (`cViaAutom = "S"`) ou manualmente para
reprocessamento de um vendedor/período específico. Ele é a rotina que **materializa** cada evento
comissionável em `EXTRVEND`, um registro por linha de item de nota/serviço/habilitação/campanha.

Trava de execução única: verifica arquivo de lock `/home4/export_bi/log/calculando_comissao.log`
antes de rodar manualmente (`ger_extrvend.prg:61-64`, mensagem exata: *"Calculo das Comissões sendo
Executado. Aguarde o Termino"*) e usa `IsRunning("ger_extrvend.xhb")` como trava adicional
(`ger_extrvend.prg:74`). Quando rodando via CRON, **aguarda** a conclusão prévia de uma rotina
externa `RECAL_COMIS` (checando a existência de 5 arquivos `.ok`:
`recal_comiss1.ok`..`recal_comiss5.ok`) antes de iniciar, fazendo polling a cada 120 segundos
(`ger_extrvend.prg:100-124`) — **[INFERÊNCIA]** essa rotina `recal_comis` não foi localizada no
código lido; presumivelmente recalcula margens/preços em `VMBASE` antes da apuração de comissão, e
precisa ser mapeada separadamente antes de portar o pipeline completo.

O período padrão de apuração, quando não informado, é o dia anterior (`DefinePeriodo(date()-1,
date()-1)`, `ger_extrvend.prg:259-261`) — ou seja, roda incrementalmente todo dia sobre o D-1. Ao
rodar manualmente para um vendedor específico, valida que o período informado esteja dentro do
período de apuração do RH (mensagem exata: *"Periodo Invalido ! Procure usar datas dentro do
Periodo de Apuracao da Comissao pelo RH. Ex.: <ini> a <fim>"*, `ger_extrvend.prg:312`).

Fonte: `ger_extrvend.prg:11-124, 234-333`.

### O gravador central: `GravaExtrato()`

Toda gravação em `EXTRVEND` passa por `Static Function GravaExtrato(...)`
(`ger_extrvend.prg:3536-3682`), com 23 parâmetros posicionais (empresa, filial, tipo, nota, série,
data, vendedor, NF de devolução, quantidade, valor unitário, código produto, código cliente, tabela,
**valor de comissão**, condição de pagamento, linha, chave, tipo de documento, extra, NF/filial de
VF de referência, PAICS, flag de serviço conjugado, chave SAP).

**Upsert por chave natural, não por ID sequencial**: a função monta uma chave de busca composta —
`DTOS(dtNf) + PadR(cTipo,10) + Str(nEmpresa,1) + cFilial + Str(nNota,6) + PadR(cCodPro,14) +
PadR(cChave,15) + Str(nQte,5) + Str(nUnit,12,2)` — e faz `DbSeek` por ela via `DbSetOrder(1)`
(`ger_extrvend.prg:3550`). Se encontrar, **atualiza o registro existente** (`rec_lock` + regravação
de todos os campos); se não encontrar, insere (`add_rec`). Isso implementa reprocessamento
idempotente: rodar `ger_extrvend` duas vezes para o mesmo período não duplica linhas de extrato,
desde que a combinação data+tipo+empresa+filial+NF+produto+chave+quantidade+valor unitário seja
idêntica — **qualquer mudança em um desses 8 campos entre execuções gera um registro novo**, não
uma atualização (comportamento a preservar/decidir explicitamente na reimplementação, pois hoje é
implícito na composição da chave).

**Controle de reprocessamento sem apagar histórico**: antes de introduzir esse mecanismo de upsert
(comentário "Bruno Pereira - 01/08/2014 - Melhoria para não deletar os registros no
reprocessamento"), o sistema aparentemente deletava e regravava tudo a cada rodada. Hoje, um arquivo
temporário `tmpReproc` (chave = `RecNo()` de `EXTRVEND`) marca quais registros pré-existentes foram
tocados nesta rodada (`ger_extrvend.prg:3572-3576`) — **[INFERÊNCIA]** presumivelmente usado após o
laço principal para identificar e reportar/eliminar registros órfãos que não foram
"reconfirmados" na rodada atual, mas o trecho que consome `tmpReproc->processou` não foi localizado
nos blocos lidos; merece checagem adicional se a rotina de limpeza de órfãos existir em outro lugar.

**Flag `ECOM_MISTA`**: para os tipos de evento `TIPO_VENDAS`, `TIPO_DEVOLUCOES`, `TIPO_SERVICOS`,
`TIPO_CANC_SERV`, `TIPO_VDA_MARKET` e `TIPO_DEV_MARKET`, a função chama
`ComissaoMista_ValidaVendedor(cVendedor, dtNf)` (`ger_extrvend.prg:3562-3564`) e grava o resultado no
campo `ECOM_MISTA` — esse flag é o que a rotina `AcrescimoComissaoMista` (ver seção própria) usa
depois para somar o faturamento elegível ao regime de comissão mista, sem precisar reconsultar a
elegibilidade do vendedor a cada linha.

**Comissão sobre "serviço cortesia" é sempre zerada**: antes de gravar, `GravaExtrato` chama
`EhServCortesia(cCodPro, nUnit)` (`ger_extrvend.prg:3551`, implementada em `ganlib3.prg:6833-6845`)
— um serviço é cortesia quando seu código começa por um prefixo de "Suporte Digital" (régua
`_SUPORTEDIG`) **e** o valor unitário é menor ou igual ao parâmetro `_GI_VLR_EMITE_RPS` (limiar para
emissão de RPS de valor simbólico, ex. R$ 0,01). Se for cortesia, **o registro não é gravado** — ou
seja, serviços de cortesia não geram nem venda nem comissão no extrato.

Fonte: `ger_extrvend.prg:3536-3682`; `ganlib3.prg:6833-6845`.

### Taxonomia de eventos (`EXTRVEND.ETIPO`)

Definida em `extrato_vendedor.ch` (constantes de 10 caracteres, `PadR`), consumida em todo
`ger_extrvend.prg`:

| Constante | Valor literal | Significado |
|---|---|---|
| `TIPO_LISTA` | `"LISTA     "` | Faturamento de Lista de Casamento — vendedor da lista ganha um % sobre a venda |
| `TIPO_SERV_GZ` | `"SERV_GZ   "` | Venda de serviço de Automação (tipo "GZ") |
| `TIPO_SERV_GIAR` | `"SERV_GIAR "` | Venda de serviço de instalação de Ar Condicionado (tipo "GIAR") |
| `TIPO_SERVICOS` | `"SERVICOS  "` | Venda de outros serviços |
| `TIPO_CANC_GZ` | `"CANC_GZ   "` | Cancelamento de serviço de Automação |
| `TIPO_CANC_GIAR` | `"CANC_GIAR "` | Cancelamento de serviço de Ar Condicionado |
| `TIPO_CANC_SERV` | `"CANC.SERV "` | Cancelamento de outros serviços |
| `TIPO_SRV_FLIFE` | `"SRV F.LIFE"` | Venda de serviço da tabela F7 (Fast Life Corporativo) |
| `TIPO_SRV_CAN_FL` | `"SRV CAN.FL"` | Cancelamento de serviço da tabela F7 |
| `TIPO_CELULARES` | `"CELULARES "` | Habilitação de celular (projeto M1) |
| `TIPO_VENDAS` | `"VENDAS    "` | Nota fiscal de venda de produtos |
| `TIPO_VDA_FLIFE` | `"VDA F.LIFE"` | Nota fiscal de venda de produtos da tabela F7 |
| `TIPO_DEVOLUCOES` | `"DEVOLUCOES"` | Devolução de venda de produtos |
| `TIPO_DEV_FLIFE` | `"DEV F.LIFE"` | Devolução de venda de produtos da tabela F7 |
| `TIPO_VDA_FUTURA` | `"VF        "` | NF de Venda Futura (VF/MF), paga só após emissão da Remessa |
| `TIPO_VDA_MARKET` | `"VDA MARKET"` | NF emitida por parceiro no Marketplace |
| `TIPO_DEV_MARKET` | `"DEV MARKET"` | Pedido cancelado após emissão de NF pelo parceiro Marketplace |
| `TIPO_MISTA_ADIC` | `"MISTA_ADIC"` | Acréscimo de Comissão Mista (registro sintético mensal) |

O campo `ECHAVE` recebe sufixos convencionais para diferenciar sub-papéis dentro de um mesmo tipo de
evento: `"-FAST"` (comissão cruzada indicação Fast Shop), `"-COOR"` (comissão de coordenador Fast
Life), `"VEND.FAST LIFE"` / `"COORD.FAST LIFE"` / `"REPR.FAST LIFE"` (produtos, não serviços, com o
mesmo padrão de papéis). Fonte: `extrato_vendedor.ch:1-35`; usos em `ger_extrvend.prg:1195,
1261-1289, 1487, 1515, 1913, 1972, 2001`.

### Fontes de dados por tipo de evento

- **Lista de Casamento** (`TIPO_LISTA`) — a partir de `FRSAID`/`FRSCOMP` filtrados por `stab = "LC"`
  e tipos de documento `VM/VF/N1/VV/XF/MF`, cruzando com `LSTCOBS` (cadastro da lista, contém o
  vendedor "dono" da lista em `bvend`) via o certificado da lista (`slst`). O percentual de comissão
  vem da régua `_COMIS_PARTIC_LISTA` (`ger_extrvend.prg:575`), aplicado sobre `qte * valor unitário
  sem encargos`. Comissão é **zerada** se a venda for anterior a 01/08/2007 e tiver NF de entrada
  associada (`lZerar`), ou se detectar devolução parcial (`lParcial`) do mesmo item/NF via
  `TLOJMOV`/histórico (função `Venda_Refaturada`, ver abaixo). Também verifica se a venda foi
  "refaturada" para o mesmo cliente da lista (`Venda_Refaturada()`, `ger_extrvend.prg:4078-4126`) —
  se sim, a comissão de lista **não é considerada de novo** (evita comissionar duas vezes uma venda
  refaturada ao noivo/noiva).
- **Serviços genéricos** (`TIPO_SERVICOS`/`TIPO_SERV_GZ`/`TIPO_SERV_GIAR`) — de `FRSERV`, filtrados
  pela lista de siglas de serviço configuradas na régua `_servicos` (convertida via
  `ConverteSiglaToTipo`), considerando apenas registros com `glanccx` (lançado em caixa) verdadeiro.
  Venda é contabilizada na data de `GetDtVengX()`/`gdtvengar` dentro do período; cancelamento
  (`gstatus="A"`, anulado) só é contabilizado no mês em que a anulação ocorreu **se** a anulação
  aconteceu **depois** do fechamento do período original (`gdttanu > data fim do período de venda`)
  — i.e., anulações no mesmo período de apuração da venda **não geram um evento de estorno
  separado**, presumivelmente porque a venda original já não terá sido gravada, ou será substituída.
  Antes de gravar o estorno, verifica se a venda original **já foi paga** (existe em `EXTRVEND` ou no
  temporário `AEXTRVEND`) — só gera o estorno se a venda original tiver sido de fato comissionada.
- **Habilitação/TECEL de celular** (`TIPO_CELULARES`) — de `FCPED_CEL`, filtro `lsitcomis == "A"`
  (situação de comissão aprovada) dentro do período (regra alternativa por `TIM/VIVO/CLARO` para
  datas anteriores a 01/05/2006, hoje código morto na prática). **Não paga comissão para tabela
  "F7"** (Fast Life Corporativo). O valor de comissão é lido diretamente de `FCPED_CEL->lvrcomis`
  (já calculado por outra rotina, não recalculado aqui).
- **Vendas de produto** (`TIPO_VENDAS`) — de `FRSAID`/`FRSCOMP`, a comissão-base é
  `ft_comis = scomis_v / ValorSemEncargos(smerc, senc_cp, dDataEmis)` (uma **taxa relativa**
  calculada a partir do total de comissão da NF dividido pelo total de mercadoria sem encargos —
  isto é, a comissão por item é a mesma taxa proporcional da nota inteira), **sobreposta** por uma
  comissão específica do item vindo de `FCPED_CP->dcomis_v` quando existe um registro casando
  produto/quantidade/valor unitário exatos (`nValComis = dqte * nUnit * dcomis_v / 100`,
  `ger_extrvend.prg:1835-1843`), e **sobreposta de novo** por `CalculaComissaoM1(...)` quando o
  vendedor é do projeto M1 e a tabela não é "LC" (`ger_extrvend.prg:1860-1863`).
- **Devoluções** (`TIPO_DEVOLUCOES`) — espelha a lógica de vendas, mas a partir de `ERENT`/`ERECOMP`
  (nota de entrada de devolução), com valores e comissão **negativos**.

Fonte: `ger_extrvend.prg:563-857` (lista), `859-1530` (serviços), `1637-2347` (vendas),
`2347-3536` (devoluções, mesma estrutura espelhada).

### Comissão cruzada Fast Life (indicação entre canais)

Quando um item é vendido/faturado na tabela "FL" (Fast Life Arquitetos) e existe um registro de
repasse de comissão em `FFL_COMIS` casando empresa/filial/pedido/tabela, o sistema grava **dois**
lançamentos de comissão para o mesmo item:

1. Um lançamento para o vendedor "de origem" (`ffl_comis->lcodven`), com valor
   `ffl_comis->lcomis_de`, chave `"VEND.FAST LIFE"`.
2. A comissão do vendedor da venda em si é então **sobrescrita** para `ffl_comis->lcomis_de`
   (produto) ou recalculada como `nComis_De := nValorProd * 0.011` / `nComis_Pa := nValorProd *
   0.004` para **serviços de automação cruzados** (percentuais **fixos no código-fonte**, não
   parametrizados por régua): `nComis_De` = 1,1% para o vendedor de origem, `nComis_Pa` = 0,4% para
   o vendedor de destino (`ger_extrvend.prg:1239-1240`).

Além disso, dois papéis adicionais recebem comissão sobre a mesma venda/serviço, **sem reduzir** a
comissão do vendedor:

- **Coordenador Fast Life** (`Coord_FastLife()`, `ger_extrvend.prg:3684-3705`) — localizado via
  `FFL_COORD` (empresa+filial+data de início de vigência mais recente ≤ data da venda; se não achar
  nenhum vigente, usa o primeiro futuro cadastrado). Ganha **0,2%** (`0.002`) sobre o valor do
  produto/serviço quando a linha vendida é "AR" (automação) na tabela "FL", chave `"-COOR"` (serviço)
  ou `"COORD.FAST LIFE"` (produto) — `ger_extrvend.prg:1466, 1954`.
- **Representante Comercial Fast Life Arquitetos** (`f_ReprCom_FastLife()`,
  `ger_extrvend.prg:3727-3764`) — localizado via `FCPED_AT->ccodcomiss` → `REPRCOM->cod_repr`. Ganha
  **0,3%** (`0.003`) fixo sobre o valor do item, apenas para tabelas "F7" ou "FL", chave
  `"REPR.FAST LIFE"` (`ger_extrvend.prg:1998`).

Esses dois percentuais (0,2% e 0,3%) e o par (1,1%/0,4%) estão **hardcoded**, sem régua associada —
qualquer alteração hoje exige deploy de código. Pontos de atenção para a reimplementação: **decidir
se esses percentuais viram parâmetros configuráveis** (recomendado) e confirmar com o negócio se
ainda estão em uso ativo (o módulo Fast Life Arquitetos parece ser legado / **[INFERÊNCIA]** de
baixo volume atual, dado seu isolamento nas tabelas "FL"/"F7").

Fonte: `ger_extrvend.prg:1239-1240, 1461-1526, 1896-1922, 1951-2008, 3684-3764`.

### Comissão Mista — regime alternativo por cargo, com teto de faturamento

"Comissão Mista" (projeto RFS 29215, 2017) é um **regime substituto** do cálculo padrão, aplicável
apenas a vendedores cujo cargo (`GANSENHA->SCARGORH`) está na lista da régua `_RHCARGO_COMISMISTA`
(`ComissaoMista_ValidaVendedor`, `lib_m1.prg:13535-13551`) **e** cuja tabela de venda atual (extraída
de `RHVENDED`, o histórico de lotação do vendedor por tabela/loja, respeitando o intervalo
`vdtini..vdtfim` vigente na data da venda) está associada a uma vigência ativa em
`COMISSAO_MISTA_TABELA` + `COMISSAO_MISTA_VIGENCIA` (`ComissaoMista_TabelaVendedor`,
`lib_m1.prg:13555-13609`), que fornece o **teto de faturamento** (`TETO_FATURAMENTO`) daquele
vendedor/região no ciclo.

- **Percentual de comissão por categoria** (`ComissaoMista_PercComissao`, `lib_m1.prg:13613-13656`):
  classifica o SKU via `Id_BPAICS(SKU)` em Acessório/Produto/Serviço/Habilitação (`cPAICS` ∈
  `{A,P,S,I}`) e busca o percentual vigente na data em `COMISSAO_MISTA_PERCENTUAL` (colunas
  `ACESSORIO`, `PRODUTO`, `SERVICO`, `HABILITACAO`, filtradas por `data_inicio <= data <= data_fim`).
- **Ciclo de apuração**: 24 do mês a 23 do mês seguinte, não o mês calendário
  (`CalculaPeriodoVigenciaComissao`, `lib_m1.prg:13659-13691`) — regra confirmada explicitamente no
  código (dias `1..23` pertencem ao ciclo iniciado no dia 24 do mês anterior; dias `24..31`
  pertencem ao ciclo iniciado no próprio dia 24).
- **Acréscimo por faturamento acima do teto** (`AcrescimoComissaoMista`, `ger_extrvend.prg:3767-4058`,
  chamada comentada/desativada na rotina `main` atual — linha 366: `*AcrescimoComissaoMista(...)`;
  **[INFERÊNCIA]** pode ter sido movida para outro job ou estar temporariamente suspensa, merece
  confirmação com o time de negócio): soma, por vendedor e por ciclo, o faturamento de
  `TIPO_VENDAS + TIPO_DEVOLUCOES + TIPO_SERVICOS + TIPO_CANC_SERV` (mais `TIPO_VDA_MARKET` +
  `TIPO_DEV_MARKET` quando `MarketPlace_Comissao_Mista(data)` estiver ativo — ver seção Marketplace),
  segregado com/sem tabela "LC" (Lista de Casamento). Se o total exceder o teto
  (`nVlrTetoFat`, de `ComissaoMista_TabelaVendedor`), a diferença acima do teto é multiplicada por
  um percentual (`nPercCom`, lido da coluna **`TETO_FAT`** de `COMISSAO_MISTA_PERCENTUAL` vigente na
  data — nome de coluna aparentemente reaproveitado para guardar um percentual, não um valor de
  teto; **atenção**: confirmar com o time de banco de dados se `TETO_FAT` é de fato uma taxa
  percentual nesse contexto, já a nomenclatura sugere um valor monetário, o que é uma inconsistência
  de nomenclatura a esclarecer antes de portar) e gravado como um único lançamento sintético mensal
  por vendedor, tipo `TIPO_MISTA_ADIC`, com o texto da chave sendo a própria matrícula do vendedor
  (`ger_extrvend.prg:4018-4050`). Cada rodada primeiro **apaga** o lançamento `TIPO_MISTA_ADIC`
  anterior daquele vendedor/ciclo antes de recalcular — o único caso, dentre todos os tipos de
  evento, onde há delete explícito em vez de upsert por chave natural.
- **Efeito em `ComisProd`**: quando o vendedor está em Comissão Mista, `ComisProd()`
  (`ganlib2.prg:56188-56194`) usa esse percentual **em vez de** qualquer outra regra de serviço da
  tabela de decisão (posição intermediária no `Do Case` — depois de M1 e Automação, antes de
  Instalação Padrão) — ou seja, Comissão Mista tem prioridade sobre a maioria das regras de serviço,
  mas **M1 e Automação continuam tendo prioridade sobre Comissão Mista** (checadas antes no mesmo
  `Do Case`).

Fonte: `lib_m1.prg:13535-13691`; `ger_extrvend.prg:3767-4058`; `ganlib2.prg:56152-56194`.

### Comissão M1 (habilitação/venda de plano de telecom)

Vendedores "atendentes M1" são identificados por `M1_ValidaVendedorM1(cCodVend)`
(`lib_m1.prg:12481-12512`) — cargo (`GANSENHA->SCARGORH`) presente na régua `_M1_ATENDE`. Para esses
vendedores:

- **Serviço (habilitação/GH etc.)**: `M1_CalcComisAtendente()` (`lib_m1.prg:12516-12551`) classifica
  o SKU (via `is_acessorio()`, prefixo em régua `_SERVICOS` ou "GH") em
  `PRODUTO`/`ACESSORIO`/**nenhum** (serviços puros ficam sem tipo, não recebem percentual por esta
  via) e chama `M1_CalcPercComis(cTipoComis, dDataDoc, @nPercCom)`
  (`lib_m1.prg:12554-12580`), que busca o percentual vigente na data em
  `M1_COMISSAO_ATENDENTES` (colunas `Produto`/`Acessorio`/`Habilitacao`/`Servico`, cada uma com
  `data_inicio`/`data_fim` próprios).
- **Fallback fixo de 10%**: se não houver `GBASECM1` (base de comissão M1) já calculada em `FRSERV`,
  a comissão default aplicada é **10%** (`* 0.10`, hardcoded) sobre a base do plano — ou o
  percentual de `ComissaoMista_PercComissao()` se o vendedor também estiver em Comissão Mista
  (`ger_extrvend.prg:1327-1365`, prioridade dada à Comissão Mista quando ambas se aplicam).
- **`ComisProd()`** (função de serviço genérica) também tem um `Case` dedicado a M1 no topo do
  `Do Case` — qualquer vendedor M1 usa `M1_CalcPercComis("SERVICO", ...)` para **todo** serviço,
  ignorando as demais regras de percentual fixo por tipo de serviço (`ganlib2.prg:56155-56161`).

Fonte: `lib_m1.prg:12481-12580`; `ger_extrvend.prg:1304-1398`; `ganlib4.prg:44584-44594`.

### Tabela de comissão de serviço por tipo (`ComisProd`)

`ComisProd(lSoComissao, cCodPro, nValor, dDataVen, cTabela, cCodVend, lConjunto, nBaseComissProd)`
(`ganlib2.prg:56133-56278`) é a função central chamada para determinar a comissão de **serviços**
(não produtos físicos) fora do fluxo batch de `ger_extrvend`, usada em telas de PDV/pedido para
mostrar/gravar a comissão no momento da venda. É uma cascata `Do Case`, avaliada na ordem abaixo —
**a primeira condição verdadeira decide o percentual/valor**, as demais não são avaliadas:

| Ordem | Condição | Regra de comissão |
|---|---|---|
| 1 | Vendedor M1 (`M1_ValidaVendedorM1`) | `M1_CalcPercComis("SERVICO", ...)`, aplicado sobre `nValor` |
| 2 | Prefixo do código em régua `_srv_automacao` | **1,5%** fixo (`nPercCom := 1.5`, hardcoded) |
| 3 | Prefixo `"GIAR"` (ar condicionado) | percentual da régua `_COMISGIAR`; se `lConjunto`, a base é recalculada via `VerBaseComissaoCJ()` (valor individualizado fora do conjunto) |
| 4 | Vendedor em Comissão Mista (`ComissaoMista_ValidaVendedor`) | `ComissaoMista_PercComissao(cCodPro, dDataVen)` |
| 5 | Prefixo em régua `_INSTALACAO` | percentual da régua `_COMISINT`; mesmo tratamento de conjunto que GIAR |
| 6 | Prefixo em régua `_garantia`, e (`lSoComissao` ou venda ≥ 01/04/2007) | valor mínimo **R$ 6** fixo se `nValor < 100`, senão **6%** fixo (ambos hardcoded) |
| 7 | Prefixo em régua `_seguro` + `_seg_quebra` + `_QUEBRA_ACIDENTAL` | se **antes** da "Nova Seguradora" (`!EhNovaSegRoubo`): R$ 3 fixo (`nValor<100`) ou 3% fixo. Se **depois**: se a tabela está na lista de exceção `_TAB_EXC_COMIS_SEG`, mantém a regra antiga (R$3/3%); senão usa o **valor mínimo** da régua `_VL_MIN_COMIS_SEG` ou o **percentual** da régua `_PORC_COMIS_SEG` |
| 8 | Prefixo em régua `_combo` | **R$ 5** fixo |
| 9 | Prefixo em régua `_nio` | percentual da régua `_comis_nio` |
| 10 | Prefixo em régua `_SUPORTEDIG` | percentual da régua `_comis_SupDig` |
| 11 | Prefixo `"GK"` (POSA — cartão) | percentual da régua `_comis_posa` |
| 12 (default) | nenhuma das anteriores | **R$ 8** fixo |

O parâmetro `lSoComissao` (quando `.T.`) faz a função retornar **o percentual/valor de referência**,
não o valor calculado — usado em telas que só precisam exibir a taxa, não o valor final. O parâmetro
`lConjunto` (venda dentro de um "conjunto"/kit) redireciona a base de cálculo para
`VerBaseComissaoCJ()` (preço individualizado do item fora do conjunto, não o rateio do preço do
kit), aplicável às regras de GIAR e Instalação Padrão.

**Observação de arquitetura**: seis das doze regras usam **valores fixos hardcoded** (1,5%, R$6/6%,
R$3/3% legado, R$5, R$8, e os limites `nValor<100`) sem régua associada — candidatos naturais a
virarem parâmetros configuráveis na reimplementação, já que as demais seis regras já são 100%
parametrizadas por régua.

Fonte: `ganlib2.prg:56133-56278`.

### Comissão de campanha "Produto Ouro" (`GOLDEN_PRODUCT`)

Campanhas de comissão diferenciada por SKU e período são cadastradas em `GOLDEN_PRODUCT`
(colunas `SKU`, `TABELA` — ou `"TT"` para "todas as tabelas" —, `DTINI`, `DTFIM`, `COMISS`,
`CATEGORIA`). `comissaoProdOuro(cSku, cTabela, dDataVenda)` (`ganlib5.prg:36118-36131`) retorna o
percentual de comissão vigente; `categoriaProdOuro()` (`ganlib5.prg:36134-36144`, adicionada em
2026 como parte do projeto "Nova Comissão"/DMND0002130) retorna a categoria associada, sinalizando
que o motor de comissão está migrando para classificar produtos por categoria em vez de só por SKU
individual.

O flag/valor de produto ouro e a comissão calculada são **persistidos em `VMBASE`** no momento da
venda via `gravaFixareProdOuroVMBASE()` (`ganlib5.prg:36152-36181`), lendo de uma tabela de log
intermediária `LOG_PED_FIXAR_PRECO` (que guarda, por NF/SKU: `FIXARGER` — preço mínimo autorizado
pelo gerente, `FIXARVEND` — preço mínimo autorizado ao vendedor, `PROD_OURO` — flag booleano,
`COMIS_OURO` — percentual da campanha):

- `VMBASE.BFIXAR_G` / `BFIXAR_V` ← preços mínimos autorizados (gerente/vendedor).
- `VMBASE.BPRDOURO` ← `"S"`/`"N"`.
- `VMBASE.BCOMISOURO` ← percentual da campanha.
- `VMBASE.BDESCONTO` ← `"S"` **se e somente se** `FIXARVEND > BVRNF` (valor autorizado ao vendedor
  maior que o valor efetivamente praticado na venda) — confirma e detalha a regra já registrada na
  Fase 1 (data-model) sobre este campo.

Uma segunda rotina, `grava_BTX_DESC_VMBASE()` (`ganlib5.prg:36184-36217`, projeto "Identificação de
Desconto", 2023), calcula o **percentual de desconto efetivo** (`VMBASE.BTX_DESC`) apenas quando o
campo ainda está vazio e há uma autorização de exceção registrada (`BTX_AUTOR` não vazio):

```
BTX_DESC = truncar( (1 − VLRVENDA / menor(FIXARGER, FIXARVEND)) × 100 , 5, 2 )
```

ou seja, o desconto é medido contra o **menor** dos dois preços mínimos autorizados (gerente ou
vendedor, o que for mais restritivo).

Fonte: `ganlib5.prg:36118-36217`.

### Política de Remuneração — comissão adicional de **gerente** (não do vendedor)

`AnalisaPoliticaRemuneracao(cCertificado)` (`ganlib5.prg:36222-36622`, projeto "Posa Virtual"/PPM474
e "Nova Comissão"/DMND0002130) é um mecanismo **totalmente separado** da comissão do vendedor: paga
um **bônus ao(s) gerente(s) de loja**, dividido igualmente entre todos os gerentes elegíveis
ativos naquela tabela de venda no momento, quando a venda se qualifica por uma combinação de
acessórios/serviços anexados à venda principal, acima do preço mínimo autorizado.

**Pré-condição de elegibilidade**: todos os itens vendidos na NF (ou vinculados ao certificado de
serviço, no caso POSA) devem ter sido vendidos **no mínimo pelo valor "Fixar Gerente"**
(`FIXARGER`) — se qualquer item da nota foi vendido abaixo desse piso, **a nota inteira perde a
política de remuneração** (`GravaPolitica := .f.`, `ganlib5.prg:36365-36366`). Há uma exceção para
assinaturas "Fast Prime" fixadas (`lFixarPrime`), cuja regra de tolerância mudou ao longo do tempo
(comparação exata antes de uma certa data de corte régua `_DT_FIXARPRIME`; com tolerância percentual
configurável via régua `_VAL_TOLERANCIA` depois, se a flag `_FIXAR_TOLERANCIA` contiver `"TRUE"`).

Também há uma exceção de não-cálculo quando a nota tem **um único item e ele é acessório**
(`is_acessorio`) — política de remuneração não se aplica a vendas isoladas de acessório
(`ganlib5.prg:36314-36320`, RFS36655 SP44/ADV919).

**Classificação de anexos**:
- **Acessórios** (`hLogPed["ISACESS"]=="S"`): contabilizados no produto de **menor valor** da nota
  (excluindo chips — `!ProdutoEhChip`), acumulando quantidade em `QTDACESS`.
- **Serviços**: cada serviço da NF, exceto POSA (código `"GK"`), é atribuído ao produto ao qual está
  vinculado (`FRSERV->GCODP`) quando o código do serviço começa por um prefixo de "elegibilidade
  própria" (garantia `GX/G2/G3`, seguro `GS/GQ`) — caso contrário, é atribuído ao produto de menor
  valor da nota, igual aos acessórios.

**Tabela de percentuais** (`PERC_POLITICA_REMUNERACAO`, uma linha de configuração ativa): tem
colunas separadas por combinação de quantidade de serviços/acessórios anexados **e** por qual piso
foi usado (Fixar Vendedor vs. Fixar Gerente) — `FIX_V_S`, `FIX_V_A`, `FIX_V_2S`, `FIX_V_2A`,
`FIX_V_SA_S`, `FIX_V_SA_A` e os equivalentes `FIX_G_*`. A escolha entre "Fixar Vendedor" e "Fixar
Gerente" depende de `lFixarVendedor`, que é rebaixado para `.F.` assim que **qualquer** item da nota
for vendido abaixo do piso do vendedor (mas ainda acima do piso do gerente) — nesse caso, toda a
nota passa a usar as colunas `FIX_G_*` (menos vantajosas presumivelmente). Regras de combinação:

- 1 serviço + 1+ acessório → `FIX_x_SA_S` (serviço) + `FIX_x_SA_A` (acessório).
- Só serviço, 2+ → `FIX_x_2S`; só serviço, 1 → `FIX_x_S`.
- Só acessório, 2+ → `FIX_x_2A`; só acessório, 1 → `FIX_x_A`.
- Se nenhuma combinação se aplicou mas há comissão de produto ouro (`COMIS_OURO > 0`), a política
  aplicada passa a ser rotulada `"OURO"` (ou `"POSA"` no fluxo POSA) mesmo sem bônus de
  acessório/serviço.

**Cálculo do valor e rateio entre gerentes** (`calculaComissaoGerente`, `ganlib5.prg:36625-36739`):
gerentes elegíveis são identificados por `GANSENHA.SCARGORH` presente na régua `_COD_COMISS_GER`,
ativos (`SGANGER.GATIVO=1`) para a tabela de venda no momento. O valor total do bônus é
`(VLRVENDA × QTD) × (régua _PERC_COMISS_GER / 100)`, **dividido igualmente** entre todos os gerentes
elegíveis encontrados (`nVlPorGerente := nVlrComissGer / nQtdeGerent`) — **zerado** se não houve
política aplicada ou se a linha já é uma devolução (`hLogPed["NFDEV"] > 0`). Grava um registro por
gerente em `TB_COMISSGER`, com checagem prévia de duplicidade pela chave natural
(empresa+filial pedido+pedido+tabela+filial NF+NF+série+SKU) para não recontar a mesma venda.

**Reversão em devolução/cancelamento** (`LancaDevComisGer`, `ganlib5.prg:46631+`): aplicável só a
tabelas presentes na régua `_TAB_POL_REMUNERACAO`. Para cada devolução/estorno do SKU vendido, gera
um lançamento **negativo** (débito) em `TB_COMISSGER` se a devolução não foi cancelada, ou um
lançamento **positivo** (crédito de estorno) se a própria devolução foi cancelada — buscando a
quantidade devolvida tanto em devoluções parciais (`FRSDV`/`ERENT`) quanto totais
(`ERENT`/`ERECOMP`), com checagem de duplicidade via `ROWNUM=1` antes de inserir, para não gerar
dois débitos para a mesma devolução em reprocessamentos.

**Ponto que precisa de validação humana**: o bloco inicial de `AnalisaPoliticaRemuneracao`
(`ganlib5.prg:36276-36308`) contém um caminho **totalmente diferente** ativado quando
`NOVA_COMISSAO == 'S'` no registro de `LOG_PED_FIXAR_PRECO` (feature flag da régua
`_NOVA_COMISSAO`, ver seção seguinte): nesse caso, a função **pula toda a lógica de política
descrita acima** e apenas grava um campo `ADC_OURO` calculado (`VLRVENDA*QTD*COMIS_OURO/100`) e
chama `calculaComissaoGerente` diretamente para cada item — ou seja, o "novo" motor de comissão
(ainda em rollout, projeto de janeiro/2026) **substitui** a política de acessório/serviço aqui
descrita por um cálculo mais simples baseado só em produto ouro. Confirmar com o time de negócio o
estado de rollout dessa flag antes de decidir qual dos dois caminhos portar como definitivo (ou se
ambos precisam coexistir por um período de transição).

Fonte: `ganlib5.prg:36222-36739`.

### Feature flag "Nova Comissão" (`_NOVA_COMISSAO`)

`novaComissaoAtiva()` (`ganlib5.prg:59891-59892`) é um one-liner: `return "SIM" $
regua("_NOVA_COMISSAO")`. É consultada ao **criar um pedido** (gravada como `NOVA_COMISSAO = "S"`/
`"N"` no próprio registro do pedido — `ganlib5.prg:35959, 36042`, comentário "DMND0002130 - Nova
comissao - Mateus C", fevereiro/2026) — ou seja, a decisão de qual motor de comissão usar (o antigo,
detalhado acima, ou o novo baseado em "Motor de Pontos"/"FastShop PRO", ver `retornaOrderIdSnakeCase`
próximo à mesma função, `ganlib5.prg:59895-59920`) é **fixada no momento da criação do pedido**, não
reavaliada depois — pedidos antigos continuam usando a régua histórica mesmo que ela seja desligada
depois. **[INFERÊNCIA]**: como as demandas `DMND0002023` (Motor de Pontos) e `DMND0002130` (Nova
Comissão) têm datas de fevereiro/maio/junho de 2026 nos comentários — ou seja, **posteriores à data
de hoje no ambiente de referência deste levantamento** —, este é um projeto em desenvolvimento ativo
no momento da extração do código; **é essencial validar com o time de negócio o estado real desse
rollout antes de decidir se a reimplementação Java deve mirar o motor antigo, o novo, ou ambos**.

Fonte: `ganlib5.prg:35959, 36042, 59891-59920`.

### Comissão do canal Marketplace (parceiros/sellers)

Vendas/devoluções de produtos vendidos por parceiros no Marketplace entram no extrato via uma
`UNION ALL` de duas subqueries Oracle direto (`MP_Pedido`/`MP_PedidoItem`/`MP_PedidoStatus`/
`MP_NFE_PARCEIRO`, `ger_extrvend.prg:441-528`) filtradas por `STATUS_MARKETPLACE_NOTA_EMITIDA` (venda)
e `STATUS_MARKETPLACE_CANCELADO` com evidência de nota emitida anteriormente (devolução/estorno,
valores multiplicados por `-1`). O valor de comissão já vem pré-calculado em
`MP_PedidoItem.VALOR_COMISSAO` — presumivelmente por `MarketPlace_Calcula_Comissao_Vendedor()`
(`ganlib4.prg:62436`, não lida em detalhe neste levantamento) em outro momento do fluxo de
integração, usando por sua vez `MarketPlace_ComissPerc()`:

**Cascata de resolução de percentual** (`MarketPlace_ComissPerc`, `ganlib4.prg:65415-65479`):
1. Se a "comissão mista" estiver habilitada para Marketplace na data (`MarketPlace_comissao_mista`,
   verifica se há registro `MP_COMISSAO.TIPO='MISTA'` vigente) **e** o vendedor for elegível
   (`ComissaoMista_ValidaVendedor`), usa `ComissaoMista_PercComissao()` — mesmo motor documentado
   acima, tratando Marketplace apenas como mais uma fonte de faturamento do ciclo.
2. Senão, busca em `MP_COMISSAO` por **tabela de venda exata** vigente na data
   (`TIPO = MP_COMISS_TABELA = "TABELA"`).
3. Se não achar, busca por **linha de produto** vigente (`TIPO = MP_COMISS_LINHA = "LINHA"`).
4. Se não achar, usa a **comissão padrão** vigente (`TIPO = MP_COMISS_PADRAO = "PADRAO"`).

Cada nível usa `ORDER BY DT_INI` e pega o **último** resultado (`aRet[Len(aRet),1]`) — ou seja, entre
vigências sobrepostas cadastradas por engano, prevalece a de data de início mais recente.

Fonte: `ganlib4.prg:65415-65502`; `ger_extrvend.prg:441-528`; `marketplace.ch`.

### Comissão do canal Chat BLA

`Busca_Comissao_BL(nEmp, cFilial, cPedido, cTab, cProduto)` (`ganlib5.prg:33126-33163`, RFS37006)
retorna o percentual de comissão para vendas originadas do canal "Chat BLA", mas **apenas** quando o
pedido tem `FCARPED->CCODTABOR == "BL"` (tabela de origem "BL") — busca em `COMISS_PERC_BL` por
`TABELA_BL` (a tabela de venda efetiva do pedido) + `SUBTAB_BL='BL'` + `LINHA_BL` (linha do produto,
de `ECADMAT->MLINHA`). Percentual zero se qualquer uma das condições não bater (tabela de origem
diferente de "BL", produto não cadastrado, ou sem linha de configuração para aquela combinação).

Fonte: `ganlib5.prg:33126-33163`.

---

## Limite de Pedido (`limite_pedido.prg`)

**Importante para a reimplementação**: apesar do nome, este módulo **não é um limite de valor de
venda/desconto do vendedor** (que é o mecanismo `bvenlim`/`bgerlim`/`bcenlim` de `VMBASE`, já
documentado na Fase 1 como "fixação de preço"). É um **limitador logístico de capacidade de
Centro de Distribuição**, por data de entrega e canal de venda, baseado em **peso e cubagem** dos
itens do pedido.

### Mecanismo

- Pedidos são classificados por canal de venda (`RetCanal`, `limite_pedido.prg:2399-2424`) a partir
  de listas hardcoded de códigos de tabela: `CORPORATIVO` (`_22_47_51_52_57_59_62_68_74_78_AE_`),
  `A2YOU` (`_89_C8_C9_D6_D8_`), `SITE` (`_92_58_`), `TELEVENDAS` (`_71_PS_`), `LISTA CASAMENTO`
  (tabela `"LC"`), e default `LOJA` — **listas de tabela hardcoded no código-fonte, não em régua**,
  ao contrário do padrão do resto do sistema (candidato natural a migrar para configuração).
- Peso e cubagem de cada item são calculados a partir de `ECADMAT` (peso/dimensões cadastrais do
  produto) com fallback em `EFHPROD` quando ausentes (`calc_item`, `limite_pedido.prg:2427-2527`);
  cubagem = `(largura × altura × profundidade) / 1.000.000.000`, arredondada a 2 casas.
- O limite propriamente dito (capacidade máxima de peso/volume por CD/data/canal) é armazenado em
  tabelas Oracle `B_CANAL`/`B_DETALHE_PEDIDO`, gerenciadas por procedures PL/SQL
  (`SP_IN_DETALHE_PEDIDO`, `SP_DE_DETALHE_PEDIDO`) — a lógica de "estourou o limite" em si roda
  **no banco** (procedure), não foi encontrada em Clipper nos trechos lidos.
- **Feriados/domingos**: ao cadastrar um novo limite para uma data, o sistema pergunta confirmação
  se a data cai num domingo (`dow=1`) ou é feriado cadastrado em `FERIADOS` (`VlDtLimite`,
  `limite_pedido.prg:2530-2568`) — mensagens de confirmação, não bloqueio automático.
- **Habilitar/desabilitar globalmente**: uma única régua `_LIMITE_PED_LIGADO_` (valor `"1"`/`"0"`)
  liga/desliga o limitador para o sistema inteiro (`HabDesLimitePedido`, `limite_pedido.prg:2571-2617`)
  — alteração exige dupla confirmação com o aviso explícito *"Esta alteracao ira gerar grande
  impacto na operacao dos Centros de Distribuicao."*

### Autorização e override ("Forçar Limite")

Três grupos de autorização, todos por régua contendo lista de logins:

- `_limite_ped_master` (+ `_desenv`) — acesso amplo: cadastro de canal/tabela/limite, relatórios,
  **e** autorização para forçar pedido acima do limite configurado (`limite_pedido.prg:70-73`,
  mensagem exata: *"você não tem autorização para forçar pedido acima do limite."*).
- `_limite_ped_operador` — acesso operacional básico ao menu.
- `_limite_ped_ti_` — autorização exclusiva para habilitar/desabilitar o limitador globalmente
  (mensagem: *"você não tem autorização para Habilitar/Desabilitar o Limitador de Pedidos."*).

O fluxo de override (`ForcaLimitePedido`, `limite_pedido.prg:1480-1746`) exige:
1. Localizar o pedido/NF já cadastrado no limitador (`B_DETALHE_PEDIDO`).
2. Se já existir uma liberação anterior registrada, exibir o motivo anterior e permitir excluí-la
   (via procedure `SP_DE_DETALHE_PEDIDO`).
3. Digitar um **motivo obrigatório** em campo de texto livre (memo, até 500 caracteres) — se vazio,
   a inclusão é cancelada com o aviso *"Conteudo em branco, cancelado inclusao do pedido..."*.
4. Confirmação explícita ("Confirma inclusão do pedido para o limitador de pedidos?").
5. O pedido é inserido acima do limite via `SP_IN_DETALHE_PEDIDO`, e o log da liberação é gravado em
   `L_PEDIDO_FORCADO` (usuário, data, motivo, timestamp) — auditoria permanente de quem liberou,
   quando e por quê.

Fonte: `limite_pedido.prg:8-109` (menu/autorização), `1480-1746` (override), `2399-2617`
(classificação/habilitação), `2732-2931` (relatório de conferência `Processa_Limite_Gan`, que casa
o limitador Oracle com os pedidos reais do GAN para auditoria/divergência).

---

## Rotinas lidas e descartadas do escopo (não relacionadas a comissão/régua/extrato)

Conforme instruído, os arquivos abaixo foram lidos para confirmar (ou não) relevância ao domínio de
comissão/régua/extrato. Achado: **nenhum dos três é parte do motor de comissão** — documentados aqui
apenas para que a próxima IA não precise reabri-los com essa hipótese.

- **`monitor_tac.prg`** — "TAC" = **Controle Integrado de Ponto** ("Controle da Jornada de
  Trabalho", `monitor_tac.prg:6-49`), um módulo de RH para registro/liberação de ponto eletrônico de
  funcionários (relógio de ponto, horas extras, afastamentos), com cadastro de cargos, parâmetros
  por cargo, painel de gestão por filial e log de liberações. Usa a régua `_rh_tac` (habilitação
  geral) e `_rh_cfg_tac` (lista de usuários autorizados a configurar). **Não tem relação com cálculo
  de comissão de vendas** — é sistema de jornada/frequência de trabalho, ainda que compartilhe a
  infraestrutura de régua e possa, em tese, alimentar indicadores de "dias trabalhados" usados em
  `BLMETADIST` (rateio de meta por dias trabalhados, ver Fase 1) — conexão **não confirmada** no
  código lido; **[INFERÊNCIA]**.
- **`painel_ocorren.prg`** — painel de acompanhamento de **importação de arquivos EDI do parceiro
  "Mercador"** (transportador/operador logístico), tabelas `CTRLEVE`/`CTRLARQ`/`CTRLARQM`/
  `CTRLARQD` (`painel_ocorren.prg:1-10`). Sem relação com comissão de vendedor.
- **`rel_gmr.prg`** — gera uma extração/relatório de faturamento ("BASE DE FATURAMENTO") a partir de
  `VMBASE` para um arquivo externo (`gmrbase`, presumivelmente consumido por um BI externo — "GMR"
  não foi decodificado no código lido, **[INFERÊNCIA]** pode ser sigla de um parceiro ou relatório
  gerencial). Não recalcula nem grava comissão; apenas replica campos de `VMBASE` (incluindo
  `bmb2`/rentabilidade) para uma tabela de destino achatada. Relevância indireta: confirma que
  `VMBASE` é a fonte de verdade para dados de venda consumidos por processos externos de BI.
- **`reenv_credlc.prg`** — script de reenvio de créditos de devolução da **Lista de Casamento**
  ("LC") entre o GAN e um site/portal externo de gestão de listas de casamento, via Web Service
  (`GeraXML`, definida em `ganlib3.prg`). Consulta uma tabela `PEND_GAN` que o próprio cabeçalho do
  arquivo marca como **não existente mais** (comentário explícito: *"Este prg tentar montar uma
  query usando uma tab não existe mais PEND_GAN"*, `reenv_credlc.prg:6-13`) — **código morto /
  quebrado**, não deve ser portado; citado aqui apenas por constar no escopo solicitado. Usa reguas
  `_LC_DATA_REENV_1/2` e `_LC_DT_ENVCRED_1/2` (datas/prazos de reenvio) que, por consequência, também
  estão provavelmente obsoletas.
- **`bl_rotinas.prg`** — não é sobre comissão, e sim sobre o **"boletim" de metas/indicadores** do
  vendedor (SAC, Pós-Pago, Faturamento, Margem, Devoluções, Cartão Fast — `Bl_Efetivacao...`,
  `bl_rotinas.prg:1007-2161`), calculando uma **nota ponderada** por indicador/sub-indicador
  (pesos em `BLPESOS`/`BLPESOSS`) a partir de metas distribuídas (`BLMETAS`/`BLMETADIST`, já
  documentadas na Fase 1) e do realizado em `VMOBJ`. **Não determina o valor em R$ pago de
  comissão** — é um sistema de **avaliação de desempenho/pontuação**, paralelo ao motor de comissão
  aqui documentado; pode alimentar bonificações à parte não cobertas neste levantamento. Ponto de
  possível conexão futura: a régua `_BOLETIM_DT_CORTE` (dia de corte para reprocessar o boletim do
  mês anterior por causa de rebate retroativo, `bl_rotinas.prg:302-310`) e o fato de o "boletim"
  rodar em cadeia após `bl_rotinas.prg` fechar o mês (`bl_boletim`, `Bl_ReplicaPesos`) sugerem que
  ele é consumido por um sistema de premiação/bônus **separado** do `EXTRVEND`, não localizado neste
  levantamento — merece investigação própria se o objetivo da reescrita incluir bonificação por
  meta, além de comissão por venda.

---

## Pontos que exigem validação humana antes de virar código Java

1. **`_NOVA_COMISSAO` / "Motor de Pontos" / FastShop PRO** (`ganlib5.prg:35959, 36042, 59891-59920,
   36276-36308`) — projeto em rollout ativo (comentários datados de fev/mai/jun de 2026, no futuro
   em relação à data de hoje no ambiente de referência). É preciso decidir com o time de negócio se
   a reimplementação mira o motor de comissão "clássico" aqui documentado, o motor novo (do qual só
   fragmentos foram vistos — `ADC_OURO` simplificado, `retornaOrderIdSnakeCase`), ou os dois em
   paralelo durante uma transição.
2. **Coluna `TETO_FAT` em `COMISSAO_MISTA_PERCENTUAL`** (`ger_extrvend.prg:3916-3926`) — usada para
   ler um **percentual** de comissão sobre o excedente do teto de faturamento, apesar do nome sugerir
   um valor monetário de teto. Confirmar com o time de dados/negócio se isso é uma inconsistência de
   nomenclatura histórica ou se há duas semânticas diferentes de "teto" coexistindo na mesma tabela.
3. **`AcrescimoComissaoMista` comentada/desativada** na rotina principal de `ger_extrvend.prg` (linha
   366) — confirmar se o acréscimo de comissão mista por faturamento acima do teto está sendo
   calculado em outro job, foi descontinuado, ou é uma regressão não intencional.
4. **Percentuais hardcoded sem régua**: comissão cruzada Fast Life (1,1%/0,4%), coordenador Fast Life
   (0,2%), representante Fast Life (0,3%), e seis das doze regras de `ComisProd` (automação 1,5%,
   garantia R$6/6%, seguro legado R$3/3%, combo R$5, default R$8). Decidir se todos migram para
   parâmetro configurável (recomendado) ou se alguns devem permanecer fixos por serem regra de
   negócio estável/legal.
5. **Tabela `GREGUA`** — gravada em paralelo a `GANREGUA` pelos scripts de manutenção, mas nunca lida
   de volta nos trechos analisados. Confirmar se ainda é consumida por algum processo antes de
   decidir não portá-la.
6. **`tmpReproc->processou`** em `GravaExtrato`/`ger_extrvend.prg` — o flag é setado mas o código que
   o consome (presumivelmente para limpar/reportar registros de `EXTRVEND` órfãos de uma rodada
   anterior) não foi localizado nos blocos lidos deste arquivo de 4.126 linhas; vale uma segunda
   passada focada nisso antes de portar o comportamento de reprocessamento.
7. **Rotina externa `recal_comis`** (`ger_extrvend.prg:100-124`) — pré-requisito do job de comissão
   via CRON, não localizada/mapeada neste levantamento; necessário mapear separadamente antes de
   portar o pipeline batch completo de ponta a ponta.
8. **Conexão `bl_rotinas.prg` (boletim/metas) com pagamento real de comissão/bônus** — não confirmada
   no código lido; se a reescrita precisa cobrir bonificação por atingimento de meta (além de
   comissão por venda), é necessário um levantamento dedicado a essa trilha.
