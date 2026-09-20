# Integrações de Cadastro (SAP, Fiscal, Fornecedor XML) e Rotinas de Apoio

> Reconstruído por engenharia reversa do código-fonte `.prg` (xHarbour/Harbour) do GAN (ERP Fast Shop
> S.A.), banco Oracle. Este documento cobre exclusivamente **regras de negócio de integração de
> cadastro** (cliente/fornecedor/transacionador) com SAP e com serviços fiscais externos, mais as
> rotinas de apoio listadas no escopo. Pressupõe conhecimento das tabelas já documentadas em
> `docs-claude/data-model/06-cadastros-cliente-fornecedor-geografia.md` (principalmente `SCADGER`,
> `SCADGERC`, `SCADCID`, `GANEMP`, `ECADMOV`, `ECADNCM`, `ECADECF`). Tabelas novas descobertas neste
> domínio (`SCADGERSAP`, `ECADECF`, `EDICPG`, `FORNECEDOR_CARGA_LIQUIDA`, `DEPARA_CODSAPGAN`) são
> descritas resumidamente onde aparecem, mas não tiveram DDL completo levantado (fora do escopo desta
> fase).
>
> Convenção: cada regra cita a fonte entre parênteses no formato `arquivo.prg:linha` ou nome de função.
> Trechos marcados **[INFERÊNCIA]** são deduzidos do código sem confirmação direta (ex.: comentário
> explícito ou teste em produção).

## Resultado da triagem de escopo (o que tem e o que não tem regra de cadastro)

Dos arquivos listados na tarefa, a análise mostrou que **nem todos tratam de cadastro**:

- `monitor_sap_v2.prg` — **sim**, é o núcleo da integração de cadastro↔SAP (monitoramento de erros de
  interface, geração de arquivo de cliente para o SAP, tabela de-para).
- `fornec_s_xml.prg` — **sim**, mantém a lista de fornecedores em exceção de emissão de XML de NF-e.
- `cpgan.prg` — **não é sobre cadastro de fornecedor**. É uma rotina de cópia da base de produção para
  o ambiente de treinamento (`/home3/xgan/gan/` → `/home/mario/`); só toca `GANSENHA` (usuários do
  sistema) e tabelas de parametrização (`SPARAMTO`, `IMPRE_NF`, `TCPG_VEN`), não `SCADGER`. Mantido no
  documento apenas por transparência de que foi lido e descartado (`cpgan.prg` inteiro).
- `ora_atu.prg` — **não é sobre cadastro**. É a rotina de recebimento/baixa de vendas do caixa PAF
  (`procRecPAF`) que contabiliza notas/cartões no SAP; usa `SCADGER` apenas para resolver o cliente do
  cupom fiscal (busca por CPF, order 3) e copiar nome/endereço para o cupom — não cria, valida nem
  sincroniza cadastro (`ora_atu.prg:1619-1623`, `2044-2168`). Confirmado por grep completo do arquivo:
  nenhuma ocorrência de inclusão/alteração de `SCADGER`.
- `manutnatopmov.prg` — **tangencial**: não é cadastro de cliente/fornecedor, mas é cadastro de
  **de-para fiscal** (`ECADMOV.TNATOPMSAF`, natureza de operação Mastersaf por tipo de movimento).
  Documentado na seção correspondente por ser integração fiscal cadastral.
- `chamadosac.prg` — **não é regra de negócio de cadastro**, é uma extração/exportação (CSV) de
  chamados do SAC cruzando `CHAMADOCRM` com `SCADGER`/`SCADCID`/`SCADGERC` só para leitura de dados
  cadastrais já existentes (endereço, e-mail, telefone) — nenhuma criação/validação de cadastro.
- `chamado.prg` — **não é sobre cadastro de cliente/fornecedor**. É um mini-sistema de chamados
  internos de TI/CPD (tabela `TIOCORR`), sem nenhuma referência a `SCADGER`/fornecedor.
- `caixa.prg`, `caixa_ecf.prg`, `caixa_lib.prg` — contêm regras relevantes de **cadastro simplificado
  de cliente no PDV** e de **cadastro de equipamento fiscal (ECF) por filial**, documentadas abaixo.
  O restante da lógica de caixa (fechamento, TEF, cartões, impressão) foi ignorado conforme instrução.
- `loja.prg` — verificado por amostragem (grep de `Function.*Cadastr|Cliente|Fornecedor` e leitura da
  função `IdentificarCliente_NotaServico`): **não contém regra de cadastro**, apenas resolve qual
  código de cliente já cadastrado deve ser usado ao vincular uma nota de serviço a uma remessa múltipla
  (`loja.prg:26000-26037`). Não há inclusão/alteração de `SCADGER`/`GANEMP`/fornecedor no arquivo.

As bibliotecas `ganlib1.prg` a `ganlib6.prg` foram varridas por `grep` de nomes de função contendo
`sap`, `ecf`, `ncm`, `integr`, `sync`, `forn`, e as funções relevantes tiveram o corpo extraído e lido
integralmente; estão descritas nas seções abaixo com a citação `ganlibN.prg:linha`.

---

## Monitoramento e reconciliação da interface GAN × SAP

A função `monitor_sap_v2()` (`monitor_sap_v2.prg:16`) é um painel interativo batch que lê arquivos de
log de erro exportados pelo SAP (`logsap*.txt`, formato tab-delimited com campos MANDT/STATUS/OBJTYPE/
MSGTYP/ZNUMBER/MESSAGE) depositados em `papel/<usuario>/`, classifica cada mensagem de erro por um
código numérico (`ZNUMBER`) e aciona uma ação de correção automática ou o disparo de e-mail para a
área responsável (`monitor_sap_v2.prg:264-1077`, função `Monta_Base()`).

### Catálogo de erros SAP tratados e ação associada

A tabela `aRelacao` (`monitor_sap_v2.prg:374-404`) enumera os códigos de erro SAP conhecidos, a área
responsável e a ação padrão. As regras de tratamento efetivo (o `ElseIf` correspondente) são:

- **"001" (CPF já cadastrado) / "002CNPJ" (CNPJ já cadastrado)** — o sistema extrai o CPF/CNPJ da
  mensagem, marca `lCliente := .t.` e incrementa o contador de ocorrências do erro para fins de
  relatório (`monitor_sap_v2.prg:497-503`). Mensagem catalogada: *"CPF XXXXXXXXXXX ja cadastrado,
  cliente SAP XXXXXXX - GAN XXXXXXX."* / *"CNPJ XXXXXXXXXXXXXX ja cadastrado, cliente SAP XXXXXXX -
  GAN XXXXXXX."* (`monitor_sap_v2.prg:374-375`).
- **"033" (Cliente não encontrado) / "102" (Cliente FAST não existe) / "104" (Fornecedor FAST não
  existe na empresa)** — o sistema extrai o código do cliente/fornecedor da mensagem de erro (posições
  fixas dependendo do código: `SubStr(...,9,7)` para "102", `SubStr(...,12,7)` para "104") e busca em
  `SCADGER` (ordem 1) (`monitor_sap_v2.prg:507-527`).
  - Se **encontrado** e o erro **não** é "104": chama `gera_cli_fisc(cod, .t.)` para **reprocessar e
    reexportar o cadastro do cliente** para o SAP (regeneração do arquivo de interface)
    (`monitor_sap_v2.prg:531`).
  - Se o erro **é "104"** (fornecedor): não reprocessa automaticamente — apenas marca `lOk := .t.` e
    sinaliza `lCliente := .t.` para acionar o fluxo de e-mail ao setor de cadastro de fornecedores
    (`monitor_sap_v2.prg:535-538`).
  - Em seguida busca por CNPJ/CPF (`SCADGER.RCGC`, ordem 3, ou via SQL quando a tabela já está migrada
    para Oracle) **todos** os códigos de cliente com o mesmo documento, e concatena-os na mensagem —
    ou seja, o sistema **detecta e reporta cadastros duplicados** com o mesmo CPF/CNPJ
    (`monitor_sap_v2.prg:540-559`).
  - Mensagem de saída gerada: *"Processado GAN - Usuario existe na tabela Scadger Fornecedor: <cod>
    Enviar e-mail para cadastro!"* ou *"...Cliente: <cod> Arquivo gerado com sucesso!"* / *"...Erro na
    geracao do arquivo"* (`monitor_sap_v2.prg:539`).
  - Se **não encontrado** em `SCADGER`: mensagem *"Processado GAN - Usuario Nao existe na tabela
    Scadger"* (`monitor_sap_v2.prg:562`) — não há criação automática de cadastro a partir do erro SAP.
- **"003" (Inscrição Estadual inválida) / "002Caracter" (caractere da IE inválido)** — busca o cliente
  em `SCADGER` e adiciona à lista `aEmailCadCli` a linha *"Cliente: <cod> - <nome> - I.E. com
  divergencia: <insc>"* para posterior envio ao setor de cadastro (`monitor_sap_v2.prg:567-571`).
- **"219" (CEP faltando) / "298" (erro de formato de campo)** — mesmo padrão: adiciona à lista de
  e-mail de ajuste de cadastro a mensagem original do SAP concatenada ao nome do cliente
  (`monitor_sap_v2.prg:577-580`).
- **"138" (e-mail inválido)** — busca o e-mail cadastrado em `SCADGERC` (ordem 1) e tenta **corrigir
  automaticamente** aplicando uma expressão regular de validação de e-mail
  (`cRegEx := "\b[!#\$%&'\*\+\-/=\?\^_`{\|}~a-zA-Z0-9]...@[a-zA-Z0-9\-]...\b"`,
  `monitor_sap_v2.prg:299,590`). Se a regex encontra um e-mail válido dentro do texto sujo, o campo
  `SCADGERC.EEMAIL` é sobrescrito com o trecho extraído (`monitor_sap_v2.prg:591-596`); caso contrário,
  o campo é **zerado** e a mensagem *"Processado GAN - E-mail nao ajustado!"* é registrada
  (`monitor_sap_v2.prg:598-599`). Se o cadastro de e-mail nem existir em `SCADGERC`: *"Processado GAN -
  E-mail nao cadastrado!"* (`monitor_sap_v2.prg:602`).
- **"107" (código de domicílio fiscal não corresponde ao endereço)** — busca o cliente em `SCADGER` e
  chama `gera_cli_fisc(cod, .t.)` para forçar a **regeração do arquivo de interface do cliente**
  (recalculando o domicílio fiscal), sem alterar manualmente nenhum campo (`monitor_sap_v2.prg:618-626`).
- **"201" (período contábil fechado) / "094" (falta autorização de período contábil)** — não há
  correção automática; a ocorrência é apenas acumulada na lista `aStatus201` para e-mail à
  Contabilidade (`monitor_sap_v2.prg:633-639`).
- **"351" (conta bloqueada para contabilização — fornecedor/cliente/conta)** — acumulada em
  `aStatus351` para e-mail ao setor de Cadastro de Fornecedores; mensagem catalogada: *"Segue
  documentos a serem analisados referente a período... (fornecedor, cliente ou conta bloqueados"*
  (`monitor_sap_v2.prg:308,641-647`).
- **"235" (conta requer classificação contábil relevante para custos)** — regra mais elaborada e
  documentada em comentário no próprio código (`monitor_sap_v2.prg:651-659`): se a referência do
  documento começa com `"FR"` (fatura de frete), busca em `TCTP` pela chave SAP (`TCHAVESAP`), depois
  em `TCONHEC` (conhecimento de frete) pela chave empresa+filial+fornecedor+número; se o campo
  `TCTAB` (tabela de classificação) estiver vazio, tenta **preencher automaticamente** a partir de
  `FRSAID.STABORIG` (se `FRSAID.STAB == "LC"`) ou de `FRSAID.STAB` (se não estiver nas tabelas
  restritas `"75_E7_89"`), fazendo `UPDATE tconhec SET tctab = ...` (`monitor_sap_v2.prg:665-692`).
  Caso a tabela já esteja preenchida mas seja uma das restritas (`75`, `E7`, `89`), apenas reporta para
  análise manual: *"Tabela: <x> Possui restricoes verificar motivo"* (`monitor_sap_v2.prg:687-688`).
- **"263" (diferença demasiado elevada para compensação)** — reconciliação de valores: localiza a nota
  em `FRSAID` (pelo valor de mercadoria embutido na própria mensagem de erro), soma os lançamentos
  correspondentes em `TLOJMOV` e em `TCREC`, e compara com `FRSAID.SMERC`; reporta divergência (valor
  superior/inferior) em texto livre, mas **não corrige automaticamente** os valores
  (`monitor_sap_v2.prg:794-869`). Comentário do autor explica o procedimento de investigação manual no
  SAP via transação `FB03` para referências `ND1...` (rebate) e `NS...` (`monitor_sap_v2.prg:785-792`).
- Qualquer outro código não mapeado: mensagem *"Nao mapeado verificar!"* (`monitor_sap_v2.prg:904`).

### Tabela de-para de código GAN ↔ SAP (`SCADGERSAP`)

Sempre que um erro de tipo "cliente"/"fornecedor" é tratado (`lCliente == .t.`), o sistema mantém uma
tabela de correspondência `SCADGERSAP` com colunas `VALIDCOD` (código válido) e `VIRTUALCOD` (código
"virtual"/duplicado apontado pelo SAP) (`monitor_sap_v2.prg:911-976`):

- Para o erro "104" (fornecedor), a mensagem do SAP é dividida em dois tokens (código válido e código
  virtual); se não vier nos dois tokens, a ocorrência é reportada em `aStatus104` para e-mail manual em
  vez de ser processada automaticamente (`monitor_sap_v2.prg:913-920`).
- Só grava o de-para se ambos os códigos (`cValidCod`, `cVirtualCod`) tiverem exatamente 7 caracteres e
  pelo menos um dos dois existir em `SCADGER` (`monitor_sap_v2.prg:926`).
- Se já existir um registro igual (mesma combinação `virtualcod+validcod`) em `SCADGERSAP` (ordem 2),
  não insere de novo (`lInsert := .f.`, mensagem *"Cliente ja cadastrado no scadgersap"*). Se existir
  um registro **diferente** pela ordem 1, o registro antigo é **excluído** antes de inserir o novo
  (`monitor_sap_v2.prg:927-941`).
- Para o erro "104" com os dois tokens presentes, adicionalmente tenta **reenviar a nota fiscal**
  associada (`cont_nota(cTipo, cChave)`, ver abaixo) e reporta se a nota foi reenviada com sucesso ou
  não (`monitor_sap_v2.prg:967-975`).
- Função `scadgersap(pCod)` (`ganlib2.prg:51190-51206`): dado um código GAN, retorna o `VALIDCOD`
  correspondente na tabela `SCADGERSAP` (ordem 1 por `pCod`) se existir, senão devolve o próprio código
  recebido — é o mecanismo de **resolução de código de cliente "correto"** usado ao montar o arquivo de
  interface do SAP (campo "código antigo") (`monitor_sap_v2.prg:1480,1560`, `nrantigo with
  scadgerSap(scadger->rcod)`).
- Existe uma segunda tabela de-para independente, `DEPARA_CODSAPGAN` (colunas `CODGAN`, `CODSAP`),
  consultada pela função `CliGan2Sap(cCli)` (`ganlib6.prg:20587-20605`) via `SELECT CODSAP FROM
  DEPARA_CODSAPGAN WHERE CODGAN = ?`. **[INFERÊNCIA]** É provável que `SCADGERSAP` e
  `DEPARA_CODSAPGAN` sirvam a fluxos de integração diferentes (ex.: o primeiro para reconciliação de
  duplicidade detectada via monitor, o segundo para uma integração mais nova/direta), já que não há
  evidência no código de que uma alimente a outra.
- `Ret_Cod_Forn(cCNPJ)` (`ganlib4.prg:2453-2521`) resolve o código de cliente/fornecedor vigente a
  partir do CNPJ/CPF quando **existem cadastros duplicados com o mesmo documento em `SCADGER`**: o
  comentário do próprio autor documenta a regra —
  > *"Funcao que retorna o codigo do cliente/fornecedor baseado no CNPJ... Desenvolvida para selecionar
  > o cliente/fornecedor vigente, pois existem cadastros com CNPJ duplicados na tabela SCADGER. Para
  > considerar o registro vigente sera utilizado o campo SCADGER->RSTATUS"* (`ganlib4.prg:2457-2462`).
  A função normaliza o documento (aplica máscara de CPF, CNPJ de 14 dígitos ou CNPJ alfanumérico de 15
  dígitos — comentário `DMND0002149 - CNPJ ALFANUMERICO`, indicando que o CNPJ alfanumérico da Receita
  Federal já está previsto no sistema) e varre todos os registros com aquele `RCGC`, retornando o
  primeiro cujo `RSTATUS == "L"` (Liberado) (`ganlib4.prg:2482-2517`). Se nenhum estiver com status
  "L", retorna string vazia.

### Geração do arquivo de cadastro de cliente para o SAP (`gera_cli_fisc` / `sl_cli_fisc`)

Esta é a rotina central de **exportação de cadastro de cliente do GAN para o SAP**
(`monitor_sap_v2.prg:1098-1611`).

- `gera_cli_fisc(pCodCli, pReprocessa)` (`monitor_sap_v2.prg:1098-1173`): ponto de entrada. Busca o
  cliente em `SCADGER` (ordem 1); só gera o arquivo se `SCADGER.RNEEDEXPOR == 0` (ainda não exportado)
  **ou** se `pReprocessa == .t.` (reprocessamento forçado, usado pelos tratamentos de erro acima). Ao
  gerar com sucesso, marca `RNEEDEXPOR := 1` (`monitor_sap_v2.prg:1132-1144`). O arquivo é salvo em
  `<pathTrabalho>/r3/clientes/cl<código>_<hora>.ger`; se o arquivo sair vazio, é apagado (`rm`); se a
  geração falhar, o arquivo recebe extensão `.err` para indicar erro; se tiver sucesso e conteúdo,
  recebe extensão `.txt` para ser recolhido pela interface (`monitor_sap_v2.prg:1152-1169`).
- `sl_cli_fisc(...)` (`monitor_sap_v2.prg:1190-1611`) monta o registro completo. Principais regras de
  mapeamento/negócio:
  - **Cartão fidelidade Cetelem/Aura**: se o CPF (documento com menos de 15 caracteres, ou seja pessoa
    física) tiver registro em `ICADCTLM` (ordem 2, busca por CPF limpo), marca `lTemCetelem := .t.` e
    extrai número do cartão, data de abertura (ano/mês), titular; código do "banco" fixo `"3015"`
    (`monitor_sap_v2.prg:1292-1309`).
  - **Perfil do cliente** (`PegaPerfil`, `ganlib2.prg:19764-19807`): se o nome do cliente for
    literalmente `"CONSUMIDOR"`, perfil fixo `"02"` (`ganlib2.prg:19768-19770`). Caso contrário, soma o
    valor total de pedidos históricos do cliente em `FCPED_AT` (por nome+código) e classifica: até
    R$2.000 → perfil `"00"`; de R$2.000,01 a R$5.000 → `"01"`; acima de R$5.000 → `"02"`
    (`ganlib2.prg:19796-19805`).
  - **Classe do cliente** (`PegaClasse`, `ganlib2.prg:19810-19824`): `"Z0"` por padrão; `"Z1"` se
    `lTemCompra` (teve histórico de compra); `"Z2"` se `lTemCetelem` (tem cartão fidelidade) — a lógica
    usa variáveis globais (`Private`) setadas pela função anterior, ou seja, **`PegaPerfil` precisa
    rodar antes de `PegaClasse`** para o resultado ser coerente (acoplamento implícito por variável
    global, não por parâmetro).
  - **Grupo de clientes SAP** (`PegaGrupo`, `ganlib2.prg:19897-19951`), documentado no próprio código
    com o de-para oficial:
    ```
    Z001 - Pessoa fisica
    Z002 - Pessoa juridica
    Z003 - Funcionario
    Z004 - Estrangeiro
    Z005 - Orgao publico
    Z007 - Consumidor generico
    Z008 - Legado GAN
    ```
    Regras de classificação, aplicadas em ordem (a última que casar prevalece):
    1. CNPJ/CPF com menos de 15 posições → `Z001` (pessoa física); com mais de 14 → `Z002` (jurídica)
       (`ganlib2.prg:19915-19919`).
    2. Se o nome contém `"CONSUMIDOR"` → `Z008` (`ganlib2.prg:19921-19923`).
    3. Se os 6 primeiros dígitos do CPF/CNPJ (sem máscara) forem `"111111"` (o CPF fictício
       `111.111.111-11` usado para consumidor genérico — ver seção do caixa de auto-atendimento
       abaixo) → `Z008` (`ganlib2.prg:19925-19927`).
    4. Se o código do cliente começa com `"V"` → `Z003` (funcionário) (`ganlib2.prg:19929-19931`).
    5. Se ainda está classificado como `Z001` (pessoa física) e a inscrição (`RINSC`) começa com `"W"`
       e o CPF **não** é válido no dígito verificador (`!cpfcgc(...)`) → reclassifica para `Z004`
       (estrangeiro) — comentário do autor: *"se tiver cpf valido, entao o grupo sera de pessoa fisica
       independente de ter RG ou nao, cf. solicitacao do Sr. Iwata"* (`ganlib2.prg:19933-19939`).
    6. Se ainda `Z001` e o código do cliente existe em `GANSENHA` (é também um usuário/funcionário do
       sistema) → reclassifica para `Z003` (`ganlib2.prg:19941-19947`).
  - **Domicílio fiscal SAP** (`PegaDomicilio`, `ganlib2.prg:19965-19991`, e a variante mais antiga
    `PegaFiscCesp`, `monitor_sap_v2.prg:1625-1650`): monta um código de 3 caracteres = `UF` + `"1"` (ou
    `UF+" "` se a IE contiver `"ISE"` — isento — apenas para pessoa jurídica) concatenado ao domicílio
    fiscal (`DDOMICILIO`) da tabela `SDOMFISC`, localizado pelo `CEP` do cliente dentro da faixa
    (`DCEPINI`/`DCEPFIM`) cadastrada para aquele código de cidade (`DCOD`). Se nenhuma faixa de CEP
    bater, a versão antiga (`PegaFiscCesp`) **força** um domicílio válido pegando a primeira faixa de
    CEP da UF (`monitor_sap_v2.prg:1644-1649`) — ou seja, o sistema nunca deixa o campo de domicílio
    fiscal vazio, mesmo sem CEP correspondente exato.
  - **Tipo de documento** (`cTipoDoc`): pessoa jurídica sempre grava espaços (regra fica comentada/
    desativada no código atual — `monitor_sap_v2.prg:1365-1370`); pessoa física: `"03"` (RNE) se a
    inscrição (`RINSC`) começar com `W`, `_` ou `Y`, senão `"01"` (RG) (`monitor_sap_v2.prg:1372`).
  - **Inscrição estadual/municipal**: aplicável apenas quando `LEN(TRIM(RCGC)) > 15` (pessoa jurídica).
    Por padrão ambos os campos recebem `"ISENTA"`. Só usa o valor real de `RINSC` se **todas** as
    condições abaixo forem verdadeiras (`monitor_sap_v2.prg:1411-1421`, comentário
    `RFS 23292 - Medeiros - REQ17`):
    - `RINSC` não contém `"ISE"`;
    - `RINSC` sem pontuação não contém `"11111"` nem `"00000"`;
    - `RINSC` sem pontuação tem mais de 4 caracteres.
    Se passar nesses critérios, verifica se contém `"CCM"` → grava em `INSCR_MUN`; caso contrário grava
    em `INSCR_EST`.
  - **Micro empresa** (`cMicro`): só avaliado para pessoa jurídica; se `RME` verdadeiro ou a inscrição
    começa com `"ISE"`, `"01"` (micro empresa); senão `"00"` (contribuinte normal)
    (`monitor_sap_v2.prg:1393-1406`).
  - **Bloqueios repassados ao SAP**: `RBLOQM` → `bloqemail` (S/N); `RBLOQ_PG` → `bloqfat`; `RBLOQ` →
    `bloqordem`, `crblb` (bloqueio), `grresp` (`"PRO"` se bloqueado, `"DIR"` se não), `clrisco`
    (`"BAS"` se bloqueado; senão `"FIS"` para pessoa física ou `"PRI"` para jurídica), `grcred`
    (`"BASE"` se bloqueado; senão `"FISI"`/`"PRIV"`) (`monitor_sap_v2.prg:1477-1502`). Ou seja, um
    cliente bloqueado no GAN (`RBLOQ = .T.`) é replicado ao SAP com classe de risco e grupo de crédito
    degradados, além do próprio flag de bloqueio de ordem.
  - **Isenção de ICMS**: campo `isentoicms := "X"` apenas quando o grupo de cliente calculado é
    `"Z005"` (órgão público) (`monitor_sap_v2.prg:1469,1548`).
  - **Fidelidade**: `"01"` se tem cartão Cetelem/Aura (`lTemCetelem`), senão `"00"`
    (`monitor_sap_v2.prg:1475,1554`).
  - **Formato de saída**: a função suporta gravar em um DBF temporário (`pSaida = "D"`, usando a
    estrutura declarada na tabela `SAP_STRU`/função `sap_stru()`, `ganlib2.prg:19994-20040`) ou em texto
    plano de largura fixa concatenando cada campo com `padr()`/`transform()` na ordem exata esperada
    pelo layout de interface (`pSaida = "T"`, ramo `Else` em `monitor_sap_v2.prg:1516-1595`). Ao final,
    remove caracteres inválidos com `LimpaCar()` antes de gravar (`monitor_sap_v2.prg:1589`).
  - Se o **CEP do domicílio principal não corresponder a nenhuma cidade cadastrada** (`SCADCID`), a
    função grava um log de erro (`logtxt("Codigo de cidade nao encontrado (rcid) ...")`) e marca
    `nRetorno := 0`, **impedindo a geração do registro para o SAP** até o cadastro de cidade estar
    correto (`monitor_sap_v2.prg:1339-1342`). O mesmo vale para o endereço de entrega quando solicitado
    (`monitor_sap_v2.prg:1320-1324`).

---

## Fornecedores em exceção de emissão de XML de NF-e (`fornec_s_xml.prg`)

Rotina de manutenção da lista de fornecedores que **não emitem NF-e eletrônica** (flag
`SCADGER.SEMIT_NFE = "NAO"`), usada, por exemplo, para o fluxo de "fornecedor sem XML" citado no
domínio de dados.

- A tela lista todos os registros de `SCADGER` com `SEMIT_NFE = "NAO"` — via `SELECT COUNT(*)...WHERE
  semit_nfe='NAO'` quando a tabela já está em Oracle, ou por `DbSeek` na ordem 7 (chave por
  `SEMIT_NFE`) no modelo DBF legado (`fornec_s_xml.prg:11-24`).
- **Controle de acesso**: as opções de incluir (`INSERT`) e excluir (`DELETE`) da lista só aparecem
  para usuários cujo login (`getenv("LOGNAME")`) está na régua de configuração `_USER_FORNE_EXC`
  (`fornec_s_xml.prg:72-75,82-84`) — ou seja, é uma lista de exceção fiscal controlada por um grupo
  restrito de usuários.
- **Inclusão** (`Insere_fornecedor`, `fornec_s_xml.prg:96-125`):
  - Solicita o código do fornecedor via busca em `SCADGER` (ordem 1, com `VIEWSEEK`).
  - **Regra de bloqueio**: se `SCADGER.RPESSOA == "F"` (pessoa física), a inclusão é **recusada** com a
    mensagem literal *"Nao e possivel incluir pessoa fisica!"* (`fornec_s_xml.prg:106-109`) — apenas
    pessoas jurídicas podem ser marcadas como "sem emissão de NF-e" nesta lista.
  - Após confirmação, grava `SCADGER.SEMIT_NFE := "NAO"` e `SCADGER.RUSER := <usuário logado>`
    (auditoria de quem alterou) (`fornec_s_xml.prg:114-120`).
- **Exclusão** (`deleta_fornecedor`, `fornec_s_xml.prg:127-146`): reverte `SEMIT_NFE` para `"SIM"` (volta
  a emitir XML normalmente) e remove o registro da grade temporária local, também registrando o usuário
  responsável em `RUSER`.

---

## Regras de validação de NCM (Nomenclatura Comum do Mercosul)

- `valida_NCM(cNCM)` (`ganlib1.prg:73991-74020`): valida o **formato** do código NCM digitado através
  de expressão regular, aceitando três granularidades: capítulo (`"99.99"`, 5 caracteres), posição
  (`"9999.9"` ou `"9999.99"`, 6-7 caracteres) ou item completo (`"9999.99.9"` ou `"9999.99.99"`, 9-10
  caracteres). Qualquer outro tamanho é automaticamente inválido (regex `"^$"`, que só casa com string
  vazia). Se inválido, exibe o alerta literal *"O codigo NCM informado nao eh valido."*
  (`ganlib1.prg:74016-74018`). **Esta função valida apenas formato, não existência do código na tabela
  `ECADNCM`.**
- `BuscaNCM(cSKU)` (`ganlib4.prg:37515-37563`): busca o NCM vigente de um SKU/produto GAN na tabela
  `ECADNCM` (campo `CODGAN`). Como podem existir múltiplos registros históricos por produto (mudança de
  NCM ao longo do tempo), a função varre todos os registros do produto e **seleciona o de maior
  `DATANCM` (mais recente) como vigente**, com desempate por maior número de registro físico
  (`RECNO()`/índice de iteração) quando as datas empatam (`ganlib4.prg:37533-37538,37551-37557`).
  Retorna um array `{status, código NCM, código NCM sem pontos}`; se não encontrar nenhum registro,
  `status = "NAO ENCONTRADO"`.
- Estas duas funções são de **cadastro/validação de produto** (NCM por SKU), não de cliente/fornecedor;
  são citadas aqui porque a tarefa pediu explicitamente regras de ECF/NCM aplicadas a cadastro, e a
  varredura de `caixa_ecf.prg`/`caixa.prg`/`caixa_lib.prg` (ver abaixo) não encontrou nenhum bloqueio de
  emissão de nota por NCM ausente — o uso de NCM no PDV (`caixa_lib.prg:35235-35296`) é apenas para
  buscar a alíquota aproximada de tributos (Lei da Transparência/IBPT), não para bloquear a venda.

---

## Cadastro de equipamento fiscal (ECF) por filial

A tabela `ECADECF` (já descrita no domínio de dados) tem sua manutenção operacional concentrada em
`caixa_ecf.prg`, função `AtivaDesativa_ECF(lDesativa, nNumCx, cFilial, cTabela, cLogin, cIP)`
(`caixa_ecf.prg:37-...`). Regras de negócio identificadas:

- **Desativação**: exige que já exista um ECF cadastrado para a combinação filial+IP do terminal
  (`ECADECF` ordem 1, chave `"1"+filial+IP`); se não existir, bloqueia com *"Nao exite impressora
  cadastrada para esse terminal de caixa: <IP>"* (`caixa_ecf.prg:80-85`). Exige informar um motivo
  (campo texto livre) e confirmação explícita antes de marcar `ESTATUS := "I"` (inativo), zerar o campo
  `EIP` e registrar usuário/data/hora da mudança (`caixa_ecf.prg:104-119`).
- **Ativação em filial que usa PAF** (`lPaf`, verificado por `SetaFilialPAF(cFilial)`): não há
  comunicação com o hardware; o usuário escolhe manualmente, de uma lista de ECFs **já cadastrados e
  disponíveis** (`ESTATUS` livre, ou seja `EIP = 0`) para aquela filial, qual serial ativar naquele
  terminal (`caixa_ecf.prg:139-191`). Se não houver nenhum ECF de reserva cadastrado na filial, bloqueia
  com *"Nao tem ECF cadastrado em reserva nesta filial. Solicite o cadastramento atraves do Depto.
  Fiscal!"* (`caixa_ecf.prg:153-156`) — evidenciando que o cadastro do equipamento fiscal em si é feito
  por outra rotina/depto fiscal, fora deste fluxo de ativação.
- **Ativação em filial sem PAF** (comunicação direta com o hardware via `PegaDadosEcf`): a rotina lê os
  parâmetros gravados na própria impressora fiscal (comandos `"0130"` = CNPJ, `"0101"` = número de
  série, `"0103"` = alíquotas, `"0107"` = dados da última redução Z) e **valida cadastralmente antes de
  ativar**:
  1. O **CNPJ gravado na impressora** deve corresponder a um registro existente em `SCADGER` (ordem 3,
     busca por `RCGC`); se não achar: *"Nao localizei o CNPJ no sistema ! Numero: <cnpj>"*
     (`caixa_ecf.prg:196-208`).
  2. A **filial vinculada a esse cliente/CNPJ** (via `GetFilialsParamto`) deve existir em `GANEMP`; se
     não existir: *"A filial <fil> nao esta cadastrada no sistema!"* (`caixa_ecf.prg:210-212`).
  3. A filial deve estar **habilitada para uso de impressora ECF** (`GetFilialECF(cFilial)`); senão:
     *"Esta filial <fil> nao esta habilitado impressora ECF!"* (`caixa_ecf.prg:214-216`).
  4. A filial informada pelo operador deve **bater exatamente** com `GANEMP.GFILIAL` encontrado a
     partir do CNPJ da impressora; senão: *"CNPJ cadastrado na impressora, nao corresponde com esta
     filial: <fil>"* (`caixa_ecf.prg:218-221`) — ou seja, **é proibido ativar, num terminal de uma
     filial, uma impressora fiscal gravada com o CNPJ de outra filial**.
  5. **Um IP só pode ter um ECF ativo por vez**: se já existe um ECF com `ESTATUS = "A"` cadastrado
     para aquele mesmo IP/filial e o serial for diferente do lido agora, bloqueia com *"Neste caixa
     ainda esta cadastro o ECF: <serial anterior>! Para cadastrar outro ECF, primeiro desative o ECF
     anterior seguindo os devidos procedimentos!"* (`caixa_ecf.prg:233-244`).
  6. **Um mesmo serial de ECF não pode estar ativo em dois terminais ao mesmo tempo**: busca por serial
     (ordem 2) e, se encontrar outro registro `ATIVO` associado a IP/filial diferente do atual, bloqueia
     com *"Este ECF: <serial> esta ativo no Terminal de Caixa: <ip> da Filial: <fil>. Se deseja
     continuar, entao primeiro desative o ECF no Terminal de Caixa indicado..."*
     (`caixa_ecf.prg:246-257`).

Essas cinco validações cruzadas (CNPJ↔SCADGER, filial↔GANEMP, filial habilitada, IP único por serial,
serial único por IP) constituem a regra de integridade de cadastro fiscal por filial: o vínculo
`ECADECF ⇄ GANEMP ⇄ SCADGER` é sempre reconferido a cada ativação de equipamento.

---

## Cadastro completo de cliente/transacionador (telas `Tela_A`/`Tela_B`/`Tela_C`)

As funções `tela_A`, `Tela_B` e `tela_C` (`ganlib4.prg:18914-20775`, chamadas em conjunto por uma tela
maior não incluída no escopo desta análise) implementam as três abas do formulário completo de
cadastro/manutenção de cliente ou transacionador (pessoa física ou jurídica) do GAN: "Dados Gerais",
"Cobrança/Entrega" e "Financeiro/Operacional" (mais uma quarta aba "B2B" cujo código está em estado
inconsistente — ver observação abaixo).

### Controle de edição e permissão

- Em todas as três abas, um cadastro só entra em modo de edição automaticamente se for **inclusão nova**
  (campos-chave vazios); caso contrário, a tela abre em modo de leitura e exige a tecla **F10** para
  editar (`ganlib4.prg:19078-19091,20182-20196,20460-20474`).
- **Regra LGPD de restrição de alteração de dados sensíveis de pessoa física**
  (`permite_alterar_clientes`, função externa ao escopo, mas cujo efeito está documentado aqui): para
  pessoa física, apenas usuários de um grupo específico (vendedores/gerentes) podem alterar campos
  sensíveis (nome, CPF, RG, data de nascimento, e-mail); se o usuário logado não pertencer a esse grupo,
  a edição é abortada com o alerta *"Conforme Lei LGPD usuario sem permissao de inclusao/alteracao!"*
  (Tela A) ou *"...inclusao de clientes!"* (Tela C, só para inclusão nova de PF)
  (`ganlib4.prg:19126-19133,20209-20216,20485-20491`).
- Usuários do SAC têm um atalho especial: se pertencem à régua `_APAGA_CLIENTES`, podem **apagar** um
  cadastro de cliente (`ApagaCLiente`, tecla F4) e bloquear/desbloquear com F12, mudando
  `SCADGER.RBLOQ` e `RSTATUS` (`"C"` = bloqueado por SAC) diretamente na tela, sem passar pelo fluxo
  completo de edição (`ganlib4.prg:18972-18990,19094-19113`).

### Aba "Dados Gerais" (`tela_A`)

- **Validação de nome**: obrigatório e validado por `Val_Nome(nome, tipoPessoa)` (função externa,
  regra não detalhada aqui) (`ganlib4.prg:19219`). Também existe um campo de "Nome Social"
  (`RNOM_S`) validado por uma variante da mesma função com um terceiro parâmetro (permite vazio)
  (`ganlib4.prg:19229-19235`) — evidenciando o suporte a nome social LGPD-compliant citado no domínio
  de dados.
- **Validação de CPF/CNPJ**: campo `RCGC` validado por `cpfcgc(valor, tipoPessoa)` (dígito verificador),
  com máscara `PictCNPJ(.T., 15)` para jurídica (suporta o novo CNPJ alfanumérico de 14→15 posições,
  comentário `DMND0002149 - CNPJ ALFANUMERICO`) ou `"999.999.999-99"` para física
  (`ganlib4.prg:19245-19269`).
- **Integração com consulta cadastral externa (Serasa/Receita Federal/SINTEGRA)**: controlada pelo
  objeto `oXml`, instância da classe `ConsultaConfieGeral` (definida em `ganlib3.prg:28900+`, fora do
  escopo desta análise mas cujo contrato é usado extensivamente aqui):
  - Se o cliente é novo **ou** o operador confirma (*"Deseja consultar os dados deste cliente no
    Serasa?[S/N]"*), e as réguas `lConsAtivaPF`/`lConsAtivaPJ` estão ligadas para o tipo de pessoa, o
    sistema dispara `oXml:solicitaConsultaCadCli(CPF/CNPJ, "S", tipoPessoa)` — consulta **síncrona**
    (`ganlib4.prg:19141-19150`).
  - Após o retorno, `oXml:aplicarRetornoSerasa()` aplica as consistências; se **não** for cliente novo,
    o resultado é persistido de imediato (`oXml:commit()`) mesmo que o usuário ainda esteja no meio do
    formulário (`ganlib4.prg:19152-19155`).
  - **Regra crítica de bloqueio de cadastro novo**: se for cliente novo e a consulta externa retornar
    "cancelado" (`oXml:lCancel`, ex.: CPF/CNPJ com restrição), o sistema exibe *"Informacao invalida no
    Serasa. Cliente nao cadastrado!"* e só permite prosseguir mesmo assim se o usuário for `master` ou
    pertencer à régua `_cadastro` **e** confirmar explicitamente; caso contrário, a inclusão é
    **abortada** (`aDados[1] := NIL`) (`ganlib4.prg:19158-19169`).
  - Quando a consulta é aceita, os seguintes campos são **sobrescritos automaticamente** com o retorno
    do serviço externo: para pessoa física — nome (`RNOM`, via `SalvaDePara`, preservando histórico de
    alteração), status (`RSTATUS := "L"` liberado), data/usuário de status, nome reduzido; para pessoa
    jurídica, adicionalmente — inscrição estadual, flag de contribuinte (`RME`, calculado por
    `At("ISE", inscricaoEstadual) > 0`), situação da IE (`RSTSIE_STG`), CEP/logradouro/complemento,
    CNAE, opção pelo Simples Nacional, número e situação de SUFRAMA, situação cadastral na Receita
    Federal e sua data/descrição, data de abertura da empresa (`ganlib4.prg:19172-19204`).
- **Consulta de CEP obrigatória**: o cadastro de endereço sempre passa por `TelaCEP(...)`, que resolve
  logradouro/bairro/cidade a partir do CEP digitado (com fallback de busca nos Correios, parâmetro
  `lBuscaCorreios := .T.`, comentário `DMND0002095` de 2026); se o CEP não puder ser identificado, o
  usuário é perguntado se deseja tentar novamente e, se recusar, a edição do endereço é **abandonada**
  (`ganlib4.prg:19310-19348`).
- **Validações obrigatórias antes de salvar** (`ganlib4.prg:19554-19578`): para pessoa jurídica, a UF
  deve validar a Inscrição Estadual informada (`val_ie`); telefone é obrigatório para PJ (*"Clientes
  P.J. necessitam que se informe o numero do telefone."*); RG/documento validado por `valida_rg`; e,
  para pessoa física, a **idade mínima LGPD** é reforçada por `LGPD_DTN_EhValida` — mensagem *"Nao e
  permitido o cadastro de cliente menor de <idade mínima> anos"* (`ganlib4.prg:19573-19578`), reforçando
  a regra já documentada em `SCADGER` de bloqueio de cadastro de menor de idade.
- **Emissão de NF-e do cliente jurídico** (`SEMIT_NFE`): tela dedicada `emissor_nfe(...)` (função
  externa) permite ajustar esse campo, com valor default `"SIM"` quando vazio (`ganlib4.prg:19607-19611,
  19625`).
- **Tipo de transportadora**: se o cadastro é de uma transportadora (`cLetra == 'T'`) ou já possui um
  tipo definido, ou o usuário pertence à régua `_USU_ALT_TRANSP`, é exibido um menu de escolha do tipo
  de transportadora (frota própria, agregado, terceiro dedicado/fracionado, Correios, logística
  reversa, frota cross docking — lista carregada de `CTT_TipoTransp()`), gravado em `SCADGERT.RTPTRANSP`
  com log de alteração via `GeraLog_cli` (`ganlib4.prg:19688-19736`).

### Aba "Cobrança/Entrega" (`Tela_B`)

- Pergunta se os endereços de cobrança e de entrega devem ser **iguais ao domicílio** principal
  (`"S"`/`"N"`); para pessoa jurídica, o endereço de entrega é **sempre** igualado ao domicílio, sem
  perguntar (`ganlib4.prg:20219-20234`, comentário *"endereço de entrega sera sempre o endereço da
  empresa"*).
- Se "não" for escolhido para algum dos dois, abre novamente a tela de CEP (`TelaCEP`) para captar um
  endereço distinto para cobrança e/ou entrega (`ganlib4.prg:20256-20344`).

### Aba "Financeiro/Operacional" (`tela_C`)

- Exibe e permite editar (somente para `master`) o **limite de crédito** (`RLIMCRED`) e os flags de
  liberação de crédito (`RBLOQ`) e de controle de recebimentos (`RBLOQ_PG`) (`ganlib4.prg:20496-20514`).
  Toda alteração grava também em `SCADGERB` (tabela de auditoria de usuário responsável pela última
  alteração financeira), criando o registro se não existir (`ganlib4.prg:20515-20522`).
- **Status cadastral de pessoa jurídica**: apenas usuários habilitados por `userlibcad(sen_nome)` podem
  alterar. Estados possíveis, exibidos no próprio código: **L**iberado, **I**nidôneo,
  I**n**ativo, **V**encido, **B**loqueado (bloqueio inicial padrão para inclusão nova,
  `cStatus := "B"`), bloqueio de **C**ompra (`ganlib4.prg:20527-20537`). A transição para o status "C"
  (bloqueio de compra) só é permitida a quem pertence à régua `_BLOQUEIOCOMPRA`, a menos que o status
  atual já seja diferente de "C" (`ganlib4.prg:20537`).
  - **Toda mudança de status exige justificativa textual com no mínimo 10 caracteres**
    (`Len(Alltrim(cJustificativa)) >= 10`) e gera **dois registros de log** em `LOG_CLI`: um para a
    mudança de status em si (de/para) e outro exclusivamente para a justificativa, incluindo a pilha de
    chamada (`WhereAmI()`) para rastreabilidade (`ganlib4.prg:20551-20606`).
- **Aba B2B (regime especial e crédito de ICMS-ST)**: campos `RB2B_REGESP` (regime especial: S/N),
  `RB2B_DESCREG` (descrição livre do regime especial, até 150 caracteres) e `RB2B_ICMSST` (crédito de
  ICMS-ST: S/N). Regra de obrigatoriedade: se `RB2B_REGESP = "S"`, a descrição do regime especial é
  **obrigatória** (*"Descricao do Regime Especial deve ser informada."*), e se ultrapassar 150
  caracteres é rejeitada (*"Descricao permite no maximo 150 caracteres."*)
  (`ganlib4.prg:20669-20716`). Toda alteração em qualquer um dos três campos gera confirmação explícita
  (*"Deseja seguir com o cadastro? [S/N]"*) e log individual por campo via `GeraLog_cli`
  (`ganlib4.prg:20725-20761`).

### Observação sobre o estado do código-fonte (achado relevante para reimplementação)

O arquivo `ganlib4.prg`, exatamente nas três funções `tela_A`, `Tela_B` e `tela_C`, contém **marcadores
de conflito de merge não resolvidos** deixados no código de produção (sintaxe de conflito de CVS/RCS,
não Git — refletido pela revisão `1.722`):

```
<<<<<<< ganlib4.prg
@ 05,68 say chr(217)+space(5)+chr(192)
@ 05,68 say "[ B2B ]" color '+n/n'
=======
>>>>>>> 1.722
```

Isso ocorre em `ganlib4.prg:18965-18970` (tela_A), `20134-20138` (Tela_B) e `20430-20436` /
`20626-20772` (tela_C). No caso de `tela_C`, o bloco de conflito de `20626` a `20772` contém uma
implementação **inteira e funcional** de uma quarta aba (interpretada, pelo conteúdo, como a lógica de
edição da aba "B2B" descrita acima — campos `RB2B_REGESP`/`RB2B_DESCREG`/`RB2B_ICMSST`), seguida de um
`=======` e um segundo `>>>>>>> 1.722` vazio. Como o Harbour/xHarbour não teria como compilar um arquivo
com esses marcadores como comentários (eles não são comentários válidos em `.prg`), **é necessário
confirmar com a equipe se esta é de fato a versão executável em produção** ou se existe uma versão
paralela sem os marcadores — este ponto deve ser esclarecido antes de tomar a lógica da aba B2B acima
como definitiva para a reimplementação. Ficou marcado aqui como **[INFERÊNCIA]** de que a lógica textual
dentro do bloco de conflito é a intenção de negócio correta (regime especial B2B + crédito ICMS-ST),
mas o estado exato do arquivo em produção não pôde ser confirmado só pela leitura estática.

---

## Cadastro de tipo de movimento → natureza de operação fiscal Mastersaf (`manutnatopmov.prg`)

Não é cadastro de cliente/fornecedor, mas é uma integração cadastral fiscal correlata (citada aqui por
ter sido lida por completo conforme solicitado):

- `ManutNatOpMov()` (`manutnatopmov.prg:11-70`) é uma tela de manutenção 1:1 que associa, para cada
  `ECADMOV.TCOD` (tipo de movimento/documento), um código de **Natureza de Operação Mastersaf**
  (`ECADMOV.TNATOPMSAF`), com origem explícita no comentário do cabeçalho: *"RFS 691 - QIF Fase 3
  (Interfaces Mastersaf GAN)"* (`manutnatopmov.prg:7`). Validação simples: o código deve ser positivo
  (`nNatOp > 0`) (`manutnatopmov.prg:47`).
- `AtualizaNatOp()` (`manutnatopmov.prg:73-311`), executável apenas pelo usuário `"CLAUDIOM"`
  (hardcoded, `manutnatopmov.prg:19`), contém uma **carga em massa hardcoded** de mais de 200 pares
  `{tipo de movimento, código Mastersaf}` (ex.: `{"VM","242"}` = Venda de Mercadoria; `{"DV","614"}` =
  Devolução), aplicados a `ECADMOV.TNATOPMSAF` após confirmação (`manutnatopmov.prg:296-305`). Vários
  comentários de linha documentam ajustes pontuais por CD ("CDEXTREMA"), por projeto ("PCR36934 - PCR
  Cancelamento") e por decisão de descarte de código fiscal ("RFS36835 - REQ.01 - (Descartar)") —
  evidenciando que essa tabela de-para fiscal é mantida por acréscimos manuais ao longo dos anos, sem
  uma fonte de verdade externa versionada (a carga está embutida no próprio `.prg`).

---

## Regras de cadastro/localização de cliente no PDV (caixa)

### Cliente "CONSUMIDOR" padrão do caixa de auto-atendimento (cadastro automático simplificado)

Ao ativar a opção de **Caixa de Auto-Atendimento** para uma filial (`CXP_OPCAO`, `caixa_lib.prg:39246
-39475`, parâmetro `cAtivaCaixaAt = "S"`), o sistema **cria automaticamente**, se ainda não existir, um
cadastro de cliente genérico "CONSUMIDOR" para servir de cliente padrão das vendas de auto-atendimento
(`caixa_lib.prg:39258-39332`):

- Código do cliente = valor parametrizado em `SPARAMTO.PCLI_CX_AT` (por empresa+filial).
- Só cria se **não existir** já um `SCADGER` com esse código (`caixa_lib.prg:39274`).
- Campos de cadastro simplificado gravados (`caixa_lib.prg:39275-39312`):
  - `RNOM` / `RNOM_C` = `"CONSUMIDOR"`.
  - Endereço, bairro e complemento preenchidos com **pontos** (`"............................"`,
    `"..............."`) como placeholder — não com espaços em branco.
  - Cidade e CEP herdados do cliente já cadastrado em `SPARAMTO.PCOD` (outro cliente de referência
    parametrizado, cuja cidade/CEP é copiada como domicílio "genérico" da filial).
  - `RORIG := "N"` (origem "novo"/gerado automaticamente).
  - `RCREDUS := 0`, **`RLIMCRED := 100000000`** (limite de crédito de cem milhões — deliberadamente alto
    para nunca bloquear por crédito).
  - `RBLOQ := .f.` (nunca bloqueado).
  - `RPESSOA := "F"` (pessoa física).
  - **`RCGC := "111.111.111-11"`** (CPF fictício canônico do cliente genérico do GAN — o mesmo valor
    verificado em `PegaGrupo` para classificar automaticamente como grupo SAP `"Z008"` — Legado GAN, ver
    seção de sincronização SAP acima).
  - `RINSC := "ISENTO"`.
  - Endereços de cobrança e entrega replicam os mesmos dados "pontilhados" do domicílio.
  - Cria também um registro correspondente em `SCADGERE` (endereço de entrega adicional, sequência 1)
    com os mesmos dados e `REGUIA := "000 00"`.
- Este é o único fluxo de **cadastro de cliente totalmente automático sem interação humana**
  encontrado no material analisado — todos os demais cadastros de cliente (mesmo o simplificado do PDV,
  se existir em outro módulo fora do escopo lido) passam por tela com validações.

### Localização de cliente/pedido durante a venda (buscas por código/documento/nome)

A função de localizar pedidos/clientes durante o atendimento no caixa (`caixa_lib.prg:~40560-40780`,
tela "Localizar Pedido pelo") oferece cinco critérios de busca, três dos quais batem exatamente com as
três ordens de índice de `SCADGER` já documentadas no domínio de dados:

- **Por código do cliente** (`SCADGER` ordem 1): valida com `VIEWSEEK` + `test_seek`
  (`caixa_lib.prg:40644`).
- **Por CPF/CNPJ** (`SCADGER` ordem 3): normaliza a máscara (detecta CNPJ alfanumérico de 15 posições
  vs. CPF de 11) antes de buscar; se não encontrar, mensagem *"CPF / CNPJ no. <doc> do Cliente nao
  localizado!"* (`caixa_lib.prg:40674-40698`).
- **Por nome do cliente** (`SCADGER` ordem 2): se não encontrar, *"Nome do Cliente nao localizado!"*
  (`caixa_lib.prg:40726-40739`).
- Mais duas opções específicas de pedido, não de cadastro: busca por número do pedido e por número de
  pedido VTEX (via `ObtemPedidoGanVTEX`) (`caixa_lib.prg:40563-40615,40743-40777`).

Não foi encontrado, dentro dos arquivos de caixa analisados, um fluxo de **inclusão de cliente durante o
atendimento normal** (fora do fluxo de auto-atendimento acima) — ou seja, o cadastro completo de cliente
via `tela_A`/`Tela_B`/`tela_C` (documentado na seção anterior, pertencente a `ganlib4.prg`) é a via
usada mesmo quando disparada a partir do caixa, e não uma versão reduzida específica de PDV.

---

## Validação de fornecedor (rotinas de apoio)

- `ValidaFornec(cFornec, lContrib)` (`ganlib5.prg:49617-49628`, comentário local *"Simulacao de entrada
  de compra"*): confirma que o fornecedor existe em `SCADGER` usando `ViewSeek` + `Test_Seek` (índices e
  posições de tela 5/43/2/23 — específico da tela de simulação de compra, fora do escopo) e, se
  encontrado, calcula se é contribuinte via `IsContribuinte(RPESSOA, RINSC, RME)` e exibe a UF do
  fornecedor (`Ret_chUFCli`). Não bloqueia nada por si; apenas informa se o fornecedor é ou não
  contribuinte para a tela chamadora decidir a régua fiscal aplicável.
- `esuframa(pFornec, lCloseScadger)` (`ganlib2.prg:53523-53545`): retorna verdadeiro se o
  fornecedor/cliente possui inscrição SUFRAMA preenchida (`SCADGER.RSUFRAMA`), reaproveitando o alias já
  posicionado quando possível para performance. Usada por regras de tributação da Zona Franca de Manaus
  em outras rotinas (fora do escopo).
- `CheckEmailFornecedor(cCodForn, pNoMsg)` (`ganlib3.prg:35249-35275`): **a validação real está
  desativada** — todo o corpo que checaria a existência de e-mail em `SCADGERC` está comentado
  (`/* ... */`), e a função sempre retorna `lRetorno := .t.` sem checar nada
  (`ganlib3.prg:35250-35274`). O comentário morto documenta a intenção original (obrigatoriedade de
  e-mail válido do fornecedor/cliente por força do *"PROTOCOLO ICMS Nr 42 CONFAZ, de 03/07/2009"* para
  recebimento do XML de NF-e), com a mensagem que seria exibida: *"Para atender o PROTOCOLO ICMS Nr 42
  CONFAZ, de 03/07/2009, que estabelece a obrigatoriedade da utilizacao da Nota Fiscal Eletronica (NF-e)
  em substituicao a Nota Fiscal, modelo 1 ou 1-A, o fornecedor ou cliente devera informar um e-mail
  valido para recebimento do arquivo XML contendo os dados de sua nota fiscal. Atualize o cadastro com
  um e-mail valido ou entre em contato com a equipe de cadastros!"*. **Para reimplementação, isto é um
  ponto de decisão de negócio**: a regra documentada nunca é de fato aplicada no código atual — é
  necessário decidir com o time de negócio se a validação deve ser reativada ou se a inatividade é
  intencional (ex.: substituída por outro mecanismo).
- **Lista de exceção "Fornecedor Carga Líquida"** (`ganlib5.prg:19302-19637`, tabela
  `FORNECEDOR_CARGA_LIQUIDA`): mantém uma lista de fornecedores aos quais se aplica um cálculo fiscal
  diferenciado ("carga líquida" de tributos). `fornecedor_carga_liquida(cCliFor)` verifica se um código
  está na lista, com cache em memória (`STATIC aFornecedorCargaLiquida`) quando em modo de reprocessamento
  em lote (`RCusto_Reproc()`), ou consulta direta caso contrário (`ganlib5.prg:19302-19317`). A tela de
  manutenção (`Cad_fornecedor_carga_liquida`/`Insere_Fornecedor`/`Deleta_Fornecedor`,
  `ganlib5.prg:19319-19431`) **restringe a inclusão a fornecedores cuja cidade cadastrada esteja no
  estado do Ceará** (`SCADCID.DUF = "CE"`); se o fornecedor pesquisado não for do Ceará, a inclusão é
  recusada com *"Fornecedor nao e' do estado do Ceara."* (`ganlib5.prg:19418-19420`). Evita duplicidade
  verificando previamente se o código já está na tabela (*"fornecedor ja' incluido na lista"*).
- **Condições de pagamento negociadas por fornecedor+SKU** (`Atu_EDICPG_TP`, `ganlib4.prg:2640-2706`):
  não é cadastro de fornecedor propriamente, mas grava/atualiza, na tabela `EDICPG` (chave `SKU+CD`,
  não mais incluindo o fornecedor na chave — comentário do autor: *"o fornecedor nao fara mais parte da
  chave, conf. acordado com Neuber"*, `ganlib4.prg:2661`), as condições fiscais/comerciais acordadas com
  o fornecedor (IPI, ICMS, condição de pagamento, juros, preço, frete), com log de auditoria completo de
  cada campo alterado via `Grava_Log_Supply` tanto em inclusão quanto em alteração
  (`ganlib4.prg:2663-2684`).
- `TrazFornec(cCodFor)` (`ganlib2.prg:77222-77236`): função utilitária trivial que retorna
  `"<código>-<nome>"` do fornecedor para exibição em tela, ou apenas o código se não encontrado — sem
  regra de negócio relevante.

---

## Resumo das mensagens de erro/alerta literais mais relevantes para reimplementação

| Contexto | Mensagem literal | Fonte |
|---|---|---|
| Fornecedor pessoa física na lista de exceção XML | "Nao e possivel incluir pessoa fisica!" | `fornec_s_xml.prg:107` |
| Cliente Serasa com restrição (cadastro novo) | "Informacao invalida no Serasa. Cliente nao cadastrado!" | `ganlib4.prg:19160` |
| LGPD - alteração sem permissão | "Conforme Lei LGPD usuario sem permissao de inclusao/alteracao!" | `ganlib4.prg:19128` |
| LGPD - inclusão de PF sem permissão | "Conforme Lei LGPD usuario sem permissao de inclusao de clientes!" | `ganlib4.prg:20487` |
| LGPD - idade mínima | "Nao e permitido o cadastro de cliente menor de <idade> anos" | `ganlib4.prg:19573` |
| Telefone obrigatório PJ | "Clientes P.J. necessitam que se informe o numero do telefone." | `ganlib4.prg:19563` |
| Descrição obrigatória regime especial B2B | "Descricao do Regime Especial deve ser informada." | `ganlib4.prg:20693` |
| Justificativa de mudança de status | (obrigatório >= 10 caracteres) "Justifique a alteracao do status" | `ganlib4.prg:20555-20556` |
| CNPJ da impressora não localizado | "Nao localizei o CNPJ no sistema ! Numero: <cnpj>" | `caixa_ecf.prg:207` |
| Filial da impressora divergente | "CNPJ cadastrado na impressora, nao corresponde com esta filial: <fil>" | `caixa_ecf.prg:219` |
| ECF já ativo em outro terminal | "Este ECF: <serial> esta ativo no Terminal de Caixa: <ip> da Filial: <fil>..." | `caixa_ecf.prg:250-252` |
| CPF/CNPJ não localizado no PDV | "CPF / CNPJ no. <doc> do Cliente nao localizado!" | `caixa_lib.prg:40692` |
| Fornecedor fora do Ceará (carga líquida) | "Fornecedor nao e' do estado do Ceara." | `ganlib5.prg:19419` |
| E-mail de fornecedor exigido por NF-e (regra desativada) | "Para atender o PROTOCOLO ICMS Nr 42 CONFAZ, de 03/07/2009..." | `ganlib3.prg:35264-35270` (código morto) |
| NCM com formato inválido | "O codigo NCM informado nao eh valido." | `ganlib1.prg:74017` |
| Cliente FAST não existe (erro SAP "102") | "Cliente XXXXXXX FAST nao existe" | `monitor_sap_v2.prg:387` |
| Fornecedor FAST não existe (erro SAP "104") | "Fornecedor XXXXXXX FAST nao existe na empresa" | `monitor_sap_v2.prg:388` |

---

## Pontos que exigem confirmação com o time de negócio antes de reimplementar

1. **Marcadores de conflito de merge não resolvidos** em `ganlib4.prg` nas três telas de cadastro de
   cliente (`tela_A`, `Tela_B`, `tela_C`) — ver seção dedicada acima. É preciso confirmar qual é o
   comportamento real em produção antes de tomar a lógica da aba B2B como definitiva.
2. **`CheckEmailFornecedor` está com a validação de e-mail obrigatório desativada** (corpo comentado) —
   decidir se a regra do Protocolo ICMS 42/2009 deve ser reimplementada como bloqueio ativo.
3. **Duas tabelas de-para de código GAN↔SAP aparentemente independentes** (`SCADGERSAP` via
   `scadgersap()`/monitor de erros, e `DEPARA_CODSAPGAN` via `CliGan2Sap()`) — não foi encontrada
   evidência de que uma alimenta a outra; confirmar com o time se são fluxos de integração distintos ou
   se há uma delas legada/obsoleta.
4. **Regra de `TC_EST`** (já sinalizada no documento de modelo de dados como conflitante) não foi
   reavaliada aqui pois não pertence ao domínio de cadastro; mantida a ressalva original.
5. **Reprocessamento automático de erro "104" (fornecedor não existe)** apenas dispara e-mail para o
   setor de cadastro, sem gerar/corrigir nada automaticamente — diferente do tratamento de "102"/"033"
   (cliente), que reprocessa e reexporta o cadastro automaticamente. Confirmar se essa assimetria é
   intencional (fornecedor sempre exige intervenção manual de cadastro) antes de replicar.
