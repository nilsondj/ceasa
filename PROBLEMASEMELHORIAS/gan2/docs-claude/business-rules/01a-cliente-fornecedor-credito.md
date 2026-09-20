# Regras de Negócio — Cadastro de Cliente/Fornecedor e Bloqueio de Crédito

> Reconstruído por engenharia reversa do código-fonte `.prg` (xHarbour/Harbour) do GAN (ERP Fast Shop
> S.A.), banco Oracle. Pré-requisito lido: `docs-claude/data-model/06-cadastros-cliente-fornecedor-geografia.md`
> (modelo de dados de `SCADGER`, `GANEMP`, `SCADCID`, `SCADGERE`, `SCADGERC`, `SCADDNE`, `SCADIBGE`).
> Este documento cobre **regras de negócio** (fluxos, validações, mensagens, máquinas de estado), não
> o modelo de dados. Toda informação deduzida (não explícita em comentário/mensagem do código-fonte)
> está marcada **[INFERÊNCIA]**. Citações no formato `arquivo.prg:linha` ou nome de função.

## Visão geral: `SCADGER` é usada tanto para Cliente quanto Fornecedor quanto Funcionário/Vendedor

Um achado estrutural importante, confirmado em `lcasam.prg:4573-4574`, é que a tabela `SCADGER` guarda
**pessoas de papéis completamente diferentes** distinguidas apenas pela primeira letra do código
(`RCOD`). A tela de cadastro manual (`CadastroClienteGan()`) exibe literalmente este legado como texto
de tela:

> `'Letra: I  (F)ornecedor  cli(E)nte  com(P)rador  (V)endedor  (T)ransportista'`
> `'          (I)nternet    (G)eral  (outros)'`
> (`lcasam.prg:4573-4574`)

Ou seja, o prefixo de uma letra no início do `RCOD` define o "papel" do registro:
- `F...` = Fornecedor
- `E...` = Cliente
- `P...` = Comprador
- `V...` = Vendedor (gerado também por `cad_func_rm.prg`, ver seção RM)
- `T...` = Transportista
- `I...` = Cliente cadastrado via Internet/site (usado por `CodCliLC()` em `ganlib3.prg:48204` e por
  `weddinglistregistration.prg`/`monitorlc.prg` para clientes de Lista de Casamento)
- `G...` = Geral (funcionário — gerado por `cad_func_rm.prg:883` como `"G"+strzero(seq,6)`)
- `U...` = Transacionador que é a própria Fast Shop/filial (excluído de integrações, ver `ganlib2.prg:36837`)

Isso não é um `CHECK CONSTRAINT` de banco, é uma convenção de geração de código mantida por múltiplas
rotinas diferentes (`Gera_Cod_Func`, `CodCliLC`, `checa_dados`), cada uma reimplementando sua própria
lógica de "achar o próximo número livre para esta letra" — **não há geração de código centralizada**;
cada fluxo de cadastro (site, RM, SAP, lista de casamento, tela manual) tem sua própria função geradora
de `RCOD`. **[INFERÊNCIA sobre robustez]**: isso implica risco de colisão de código caso duas rotinas
gerem para a mesma letra em paralelo — o próprio código já trata isso defensivamente em
`CadastraClienteSitexGAN` (ver seção de concorrência abaixo).

---

## Cadastro de Cliente — Validações (API `api-customer.prg` / função central `CadastraClienteSitexGAN`)

### Fluxo de consulta (`getCustomer`)

A função `getCustomer` (`api-customer.prg:19-352`) é o endpoint de consulta de cliente por CPF, CNPJ,
nome ou código (`id`). Regras:

- Exatamente um parâmetro de busca deve ser informado (CPF, CNPJ, name ou id); caso contrário retorna
  erro `"incorrect number of parameters"` ou `"invalid parameter or missing required parameter"`
  (`api-customer.prg:47-82`).
- CPF é validado com `cpfcgc(...,"F")` e deve ter máscara de 14 posições; CNPJ com `cpfcgc(...,"J")` e
  19 posições (suporta CNPJ alfanumérico, ver seção CNPJ Alfanumérico abaixo) — senão erro `"invalid CPF"`
  / `"invalid CNPJ"` (`api-customer.prg:53-65`).
- Quando a busca é por CPF, antes de buscar em `SCADGER` a rotina chama `PosicionaClienteCPF` para
  primeiro tentar localizar (e copiar, se necessário) o cadastro na área de staging `SERCON`
  (ver seção "Área SERCON" abaixo) (`api-customer.prg:121-127`).
- **Bloqueio LGPD de exibição**: antes de retornar os dados, a função chama `ehcliente_bloq()`. Se o
  cliente estiver bloqueado, a API **não revela que o cliente existe** — retorna a mesma mensagem de
  bloqueio ao invés de expor os dados:
  > `"500 - Identificamos que por algum motivo este cadastro encontra-se bloqueado! Por favor, oriente o
  > Cliente a entrar em contato com nosso SAC pelo telefone (11) 3003-3728 (Sao Paulo) ou 0800 010 3728
  > (demais localidades) para que possamos ajuda-lo!"` (`api-customer.prg:136`, comentário PPPM663 —
  > "Ajuste no Cadastro de Clientes Menores 12 anos - LGPD").
  Note que o comentário do requisito é sobre "clientes menores de 12 anos" mas o texto da mensagem é
  genérico ("por algum motivo") — a regra de bloqueio de exibição está acoplada ao mesmo mecanismo usado
  para bloqueio geral, não apenas ao caso de menor de idade **[INFERÊNCIA]**.
- Campos sensíveis inibidos por LGPD: `gender` (sexo) é sempre retornado como `""` no JSON de resposta
  independentemente do valor gravado, com comentário explícito "Yuri Cabral - ajuste para liberação de
  venda PJ" e "BRC_PPM684 Req.1.3 - Inibir campos sexo e estado civil" (`api-customer.prg:150,154`).
- Endereço de entrega para Pessoa Jurídica: o comentário no código deixa explícito que **deveria** ser
  sempre igual ao de cobrança, mas o bloco que fazia isso está **comentado/desativado**
  (`api-customer.prg:196-202`) — atualmente pessoa jurídica também pode ter endereços de entrega
  múltiplos vindos de `SCADGERE`, com uma peculiaridade de SQL: quando é PJ, a query busca apenas
  1 linha (`ROWNUM = 1 ORDER BY recode DESC`), ou seja, só o endereço de sequência mais alta é
  retornado para PJ, enquanto PF recebe todos os endereços (`api-customer.prg:208-215`). **[Comportamento
  suspeito preservado]**: regra de negócio pretendida (endereço de entrega PJ = de cobrança) foi
  desativada e substituída por um comportamento parcial (só retorna o endereço de sequência mais alta),
  sem uma explicação de por que a regra original foi abandonada.
- Consulta de "precisa atualizar" (`needUpdate`) para pessoa jurídica: a data da última consulta ao
  SERASA (`RDTCONS`) é validada contra o parâmetro de sistema (régua) `ValidadeConsSerasaPJ`; se
  `hoje - RDTCONS >= ValidadeConsSerasaPJ` (dias) ou a data estiver vazia, `needUpdate := true`
  (`api-customer.prg:271-272`).
- `isContributor` (se o cliente é contribuinte de ICMS) é sempre recalculado via `IsContribuinte()`
  (ver seção própria) e nunca lido de um campo persistido isolado (`api-customer.prg:327`).

### Fluxo de gravação (`postCustomer`)

`postCustomer` (`api-customer.prg:769-1087`) cadastra ou atualiza um cliente. Validações, em ordem:

1. **CPF/CNPJ mutuamente exclusivos**: se ambos vierem preenchidos, erro `"invalid parameters: both CPF
   and CNPJ are informed"` (`api-customer.prg:801-803`).
2. Validação de dígito verificador de CPF/CNPJ via `cpfcgc()`, com máscara de tamanho fixo esperado
   (14 para CPF, 19 para CNPJ) (`api-customer.prg:807-819`).
3. Se `id` for informado e não vazio, é tratamento de **atualização**: exige que o tamanho do `id`
   seja igual ao tamanho de `SCADGER->RCOD` e que o registro exista, senão `"invalid id"`
   (`api-customer.prg:867-874`). Se `id` estiver vazio, é tratamento de **inclusão**: verifica
   duplicidade por CPF/CNPJ (ordem 3 de `SCADGER`) e recusa com `"customer already exists"` se já
   existir (`api-customer.prg:878-883`).
4. `personType` deve ser `"F"` ou `"J"`, senão `"invalid personType"` (`api-customer.prg:893-898`).
5. **Regra LGPD de idade mínima para Pessoa Física** (detalhada na seção própria abaixo):
   data de nascimento é obrigatória para PF e deve satisfazer a idade mínima configurada em régua
   (`api-customer.prg:900-915`).
6. Para PJ, valida-se o conjunto de "dados adicionais" (`additionalInfo`) via `ValidaDadosAdicionais`
   — na prática, apenas valida se a data da última consulta ao SERASA está dentro do prazo (régua
   `ValidadeConsSerasaPJ`); se estiver vencida, erro `"additionalInfo.dateLastSearch: update needed"`
   (`api-customer.prg:1093-1133`).
7. Endereço de cobrança é validado por `validateAddress()` (ver seção própria).
8. Telefone: se informado, deve ter exatamente 10 dígitos numéricos, senão `"Telefone invalido"`
   (`api-customer.prg:949-951`). Celular: se informado, deve ter exatamente 11 dígitos, senão
   `"Celular invalido"` (`api-customer.prg:962-964`). **Pelo menos um dos dois é obrigatório**: se
   ambos vazios, erro `"Necessario ao menos um numero de telefone para contato"`
   (`api-customer.prg:967-969`).
9. Se todas as validações passarem, delega a gravação real para `CadastraClienteSitexGAN` (ver seção
   central abaixo), passando `lValidaCamposNFE := .T.` — o que ativa validações adicionais de tamanho
   de campos exigidos para emissão de NF-e (nome, endereço, bairro, número).
10. Em caso de sucesso e cenário de **inclusão** (não veio `id`), o próprio `billingAddress` recebido é
    reaproveitado para criar automaticamente o primeiro endereço de entrega do cliente, chamando
    `postCustomerAddress` internamente com `sequence := 0` (indicador de novo endereço)
    (`api-customer.prg:1049-1063`).

### Validação de endereço (`validateAddress`)

Função reutilizada por `getCustomer`, `postCustomer` e `postCustomerAddress` (`api-customer.prg:1194-1299`).
Pontos relevantes:

- **Kill-switch por régua**: se a régua `_APPVEND_VLD_ADDRESS` não contiver `"S"`, a função **não valida
  nada e retorna sempre verdadeiro** (`api-customer.prg:1210-1212`) — ou seja, toda a validação de
  endereço abaixo pode ser completamente desligada por parâmetro de sistema, sem alterar código.
- Campos obrigatórios: `streetName`, `type`, `number`, `streetType`, `neighborhood`, `city`, `zipCode`,
  `state` (complemento é opcional) — mensagens de erro amigáveis em português, ex.: `"Endereco: Bairro
  nao foi informado"` (`api-customer.prg:1227-1247`).
- O CEP deve existir na base DNE (`SCADDNE`); se não existir, erro `"CEP [...] nao cadastrado na base
  DNE"` (`api-customer.prg:1259-1262`).
- UF e Cidade informados devem ser **idênticos** (string exata, maiúsculo, sem trim) ao que está
  cadastrado na base DNE para aquele CEP — qualquer divergência de grafia gera erro (`api-customer.prg:1264-1274`).
- O `type` (tipo de imóvel) deve existir em `CADIMOVEL` (`api-customer.prg:1277-1280`).

### `CadastraClienteSitexGAN` — função central de cadastro/atualização de Cliente/Fornecedor (`ganlib4.prg:61867-62285`)

Esta é a rotina que **todas as portas de entrada de cadastro de cliente convergem para chamar**
(API REST do App do Vendedor, integração MarketPlace via MQ em `receive_customer_web.prg`, etc.).
Regras de negócio, na ordem em que são aplicadas:

1. **Determinação Pessoa Física/Jurídica** puramente pelo tamanho do documento após remover máscara:
   se o CPF/CNPJ sem máscara tiver mais de 11 caracteres, é tratado como Jurídica; senão Física
   (`ganlib4.prg:61949-61953`). Não há um campo de entrada explícito dizendo o tipo de pessoa — é
   inferido do documento.
2. Validação de dígito verificador via `cpfcgc()` — para CNPJ, o valor é preenchido à esquerda com
   zeros até 15 posições antes de validar, suportando o **CNPJ alfanumérico** (ver seção própria)
   (`ganlib4.prg:61955-61960`).
3. **Bloqueio hardcoded do CNPJ da própria Fast Shop**: se o CNPJ informado pertencer à Fast Shop
   (prefixo de 8 ou 9 dígitos `"43708379"`), a inclusão é recusada com a mensagem:
   > `"CNPJ do cliente foi informado o da Fast Shop, cancele o pedido"` (`ganlib4.prg:61975-61976`,
   > comentário "Nao ira aceitar o CNPJ da Fast Shop indicado no Cliente").
   Este é um valor de CNPJ **hardcoded no código-fonte**, não parametrizado por régua — mudança de
   CNPJ corporativo exigiria alteração de código.
4. **Validação de Inscrição Estadual para PJ**: se IE for informada, é validada contra a UF via
   `ValidaIE()` (que por sua vez chama `val_ie()`), com mensagem detalhada incluindo IE, UF, CNPJ e
   razão social (`ganlib4.prg:61979-61980`).
5. **Validação/enriquecimento automático de CEP via API dos Correios**: se o CEP informado não existir
   na base local `SCADDNE`, a rotina **não rejeita de imediato** — primeiro tenta chamar
   `ProcessaCEP_Invalido()` (integração externa aos Correios) para cadastrar o CEP automaticamente na
   base; só rejeita com `"CEP Invalido [...]"` se essa tentativa de auto-cadastro também falhar
   (`ganlib4.prg:61983-61996`, comentário "DMND0002095 - REQ03 - Bob AI... Tenta consultar API dos
   Correios e cadastrar CEP antes de registrar inconsistencia"). Existe também uma distinção de
   submotivo `"TIPO_CEP"` (CEP de tipo não permitido, ex.: caixa postal) que gera mensagem diferenciada
   (`ganlib4.prg:61988-61991`).
6. **Validações de tamanho de campo exigidas apenas quando `lValidaCamposNFE` está ativo** (usado pela
   API do vendedor): nome (2 a 60 caracteres), endereço formatado (2 a 60), bairro (2 a 60), número
   (1 a 60, não vazio) (`ganlib4.prg:61999-62009`).
7. **Resolução do código da cidade**: usa o `DCOD` do CEP encontrado na base DNE; se vier zerado, tenta
   `VdNomeCidade()` por nome+UF. Há uma correção automática de dados mestres: se a régua
   `_ATIVACADCID` estiver em `"S"` e o `SCADDNE` tiver `DCOD` vazio mas a busca por nome tiver
   encontrado uma cidade válida, e o CEP estiver dentro da faixa cadastrada em `SDOMFISC` para aquela
   cidade, o sistema **grava de volta no `SCADDNE`** o código de cidade encontrado, e loga a correção
   via `GravaLog_lgpd_codcid` (`ganlib4.prg:62012-62030`). Ou seja, o cadastro de cliente pode
   silenciosamente corrigir a base de CEPs.
8. Se, mesmo após a resolução acima, a cidade continuar não identificada em `SCADCID`, a inclusão é
   rejeitada com `"Codigo da cidade nao reconhecido: CIDADE: ... UF: ... CEP: ... , Cod Cidade: ..."`
   — **porém apenas se `lValidaCEP` estiver ativo** (parâmetro que pode desabilitar totalmente essa
   trava, usado por integrações como VTEX) (`ganlib4.prg:62036-62041`).
9. **RG/Inscrição Estadual — regras de "isenção" automáticas**:
   - Para Pessoa Física, se o RG vier vazio, é preenchido automaticamente com o valor sentinela
     `"1111111111111X"` em vez de rejeitar o cadastro (`ganlib4.prg:62046`). **[Comportamento
     suspeito preservado]**: um RG "fake"/sentinela é gravado silenciosamente; não há flag separado
     indicando que o RG é fictício — qualquer relatório que use `RINSC` de PF sem checar esse valor
     mágico pode se enganar.
   - Para Pessoa Jurídica sem RG/IE isento explicitamente marcado como isento (`"ISENT"` no texto), se
     o RG vier vazio, o sistema força `cRg := "ISENTO"` e marca uma flag interna `lForcarIsento := .T.`
     (`ganlib4.prg:62049-62052`), que mais adiante impede que o campo de IE de um cliente já cadastrado
     seja sobrescrito nesse cenário (`ganlib4.prg:62176-62180`, comentário "PRB0032834450 - Nao
     sobrescrever RINSC quando pedido VTEX e cliente ja possui IE cadastrada").
   - Validação de formato de RG/IE via `valida_rg()` — ver seção própria.
10. **Verificação de duplicidade de cliente (concorrência)**: a rotina primeiro tenta localizar o
    cliente existente via `PosicionaClienteCPF()`. Se não encontrar, **gera um novo código via
    `PegaId("SCADGER","00")`** e insere. Existe uma trava explícita de corrida (race condition) contra
    processamento simultâneo do mesmo pedido: se o código recém-gerado terminar em um dígito par
    (`"24680"`), a rotina tenta **até 5 vezes, com espera de 0.5s entre tentativas**, reconsultar se
    nesse intervalo outro processo já inseriu um registro com o mesmo CPF/CNPJ; se sim, descarta o
    código gerado e usa o que já existe (`ganlib4.prg:62129-62140`, comentário "PPM845 - Assessment
    Financeiro... evitar cadastro de cliente duplicado - ocorre no processamento simultaneo de mais de
    um pedido"). **[INFERÊNCIA]**: a checagem só é feita para códigos terminados em dígito par — sugere
    que a heurística original só cobria parte dos casos de corrida (possivelmente uma correção pontual,
    não uma solução geral de concorrência).
11. **Limite de crédito (`RLIMCRED`) e demais campos financeiros só são inicializados na criação**: se
    for cliente novo (`lCria_SCAD`), `RLIMCRED := 0`; se já existir, o valor de crédito **é preservado**
    e não sobrescrito a cada novo pedido (`ganlib4.prg:62187`, comentário explícito: "Projeto Plataforma
    i+5.0... Esta zerando o sado a cada novo pedido" — indicando que esse comportamento (preservar o
    saldo) foi uma correção de um bug anterior em que o limite de crédito era zerado indevidamente a
    cada novo pedido).
12. **Regra de definição de "Contribuinte" (`RME`)**: quando aplicável (`lValidaRME`, calculado apenas
    quando o cliente é novo ou quando a IE informada é diferente da já cadastrada, e somente para PJ),
    o campo `SCADGER->RME` é definido como verdadeiro (ou seja, **não** contribuinte, ver semântica
    invertida na seção `IsContribuinte`) quando a pessoa não é jurídica, **ou** quando é jurídica e a
    Inscrição Estadual contém a substring `"ISE"` (isento) (`ganlib4.prg:62231-62233`, comentário
    "RFS23292 - Assume cliente PJ com inscricao Isento como sendo NAO CONTRIBUINTES").
13. **Endereço de entrega**: só é sobrescrito com o endereço de cobrança recém-informado se estiver
    vazio **ou** se o parâmetro `lAlteraEnderecoEntrega` for verdadeiro — ou seja, por padrão, o
    endereço de entrega de um cliente já cadastrado não é alterado automaticamente por uma atualização
    de cadastro (`ganlib4.prg:62218-62227`).
14. **Auditoria automática**: qualquer alteração efetiva em `SCADGER` é detectada por
    `DadosAlterados(aDadosAntes,"SCADGER")` (comparação antes/depois via `scatter`) e, se houver
    diferença, registrada via `RegAlteracao("SCADGER", rcod)` (`ganlib4.prg:62250-62252`). O mesmo
    padrão de auditoria (`RegAlteracao`) é aplicado à tabela de e-mails `SCADGERC`, incluindo o(s)
    e-mail(s) anterior(es) como evidência (`ganlib4.prg:62266`).
15. **Disparo automático de exportação para o SAP**: se o cadastro foi uma **inclusão** (não alteração)
    e não houve inconsistência, a rotina chama `Gera_Cli(cCodGANRetorno)` incondicionalmente, "para
    forçar envio do cliente para o SAP quando novo cliente" (`ganlib4.prg:62277-62279`, comentário
    "Cleber La Luna - PPM 845 - Assessment Financeiro"). Esse envio gera um arquivo de exportação
    (`.ger`/`.txt`) em disco no diretório `r3/clientes/` para posterior processamento pela integração
    SAP (`ganlib2.prg:36822-36904`), e marca `SCADGER->RNEEDEXPOR := 1` após sucesso.
16. Se o pedido é originado da VTEX (`lPedVTEX`), adicionalmente é chamada `GeraCliSaneadoVtex(...)`
    (integração de "saneamento"/normalização de cadastro específica do canal VTEX).

### Formato hardcoded do RG/IE para clientes PJ contribuintes

Quando a Pessoa Jurídica não está isenta, o RG/IE é forçado ao formato `"@r !!!.!!!.999.999.999"` (até
15 posições) e depois é feito um recorte para eliminar zeros à esquerda que restaram da máscara
(`ganlib4.prg:62056-62068`) — uma lógica de limpeza de máscara feita caractere a caractere, sem uso de
uma função utilitária central de formatação de IE.

### Validação de RG/IE (`valida_rg`, `ganlib4.prg:17031-17102`)

Regras de formato (aplicam-se tanto a RG de PF quanto a IE de PJ, usando a mesma função):
- Obrigatório: `"Obrigatorio o Preenchimento da Inscricao Estadual"` (PJ) ou `"...do RG"` (PF)
  (`ganlib4.prg:17041-17043`).
- Para PF, mínimo de 3 caracteres, senão `"RG preenchido esta muito curto"` (`ganlib4.prg:17044-17046`).
- Deve começar por letra ou número (`ganlib4.prg:17064-17067`).
- Não pode conter espaço em branco (`ganlib4.prg:17068-17071`).
- Caracteres permitidos além de alfanuméricos: apenas ponto (`.`) e hífen (`-`); qualquer outro
  caractere é rejeitado com a mensagem citando o caractere inválido (`ganlib4.prg:17072-17079`).
- Não pode haver dois separadores consecutivos (`..`, `--`, `.-`, `-.`) (`ganlib4.prg:17081-17087`).
- **Não pode ser todo o mesmo caractere repetido** (ex.: `"111111111"`), rejeitado com `"Numero [...]
  nao permitido."` (`ganlib4.prg:17092-17095`) — proteção contra digitação "preenchimento de
  formulário" fraudulenta/lixo.

### `IsContribuinte` — definição de cliente contribuinte de ICMS (`ganlib4.prg:72468-72502`)

Nota: o código-fonte desta função contém **marcadores de conflito de merge não resolvidos**
(`=======` e `>>>>>>> 1.722` nas linhas `ganlib4.prg:72469` e `72473`) convivendo com duas assinaturas
de função quase idênticas (uma com parâmetro `lRevenda`, outra sem) — **[comportamento suspeito
preservado]**: isso é evidência de um merge de controle de versão malfeito que **foi para produção**
sem ser limpo; a segunda declaração (sem `lRevenda`) é a que efetivamente vale em Harbour (última
declaração prevalece), então o parâmetro `lRevenda` mencionado no comentário da linha 72470-72471
("Parametro lpaf -> RFS29985...") está **morto/não utilizado** e o texto do comentário faz referência a
um parâmetro que não existe na assinatura vigente.

Regra de negócio (independente do detalhe de merge): um cliente é "Contribuinte" (para fins de
tributação ICMS/venda interestadual) segundo dois modos:
- **Modo padrão** (`lPaf = .F.`): só é contribuinte se for Pessoa Jurídica **e** não estiver marcado
  como isento (`lFlag_rme`, que é o campo `SCADGER->RME`) (`ganlib4.prg:72480-72485`).
- **Modo PAF** (`lPaf = .T.`, usado por integrações fiscais para não rejeitar nota do PAF): só é
  contribuinte se for PJ **e** a Inscrição Estadual não estiver vazia e não contiver a substring
  `"ISE"` (`ganlib4.prg:72487-72492`).
- **Exceção hardcoded para Operador Logístico**: se o cliente atual (`SCADGER` já posicionado) for PJ
  e a filial associada via `getfilialsparamto()` estiver na lista de filiais de Operador Logístico
  (`FiliaisOpLog()`), a função **força** o retorno para "é contribuinte" mesmo que as regras acima
  digam o contrário — comentário explícito: "Forcar para que sempre o Operador Logistico seja
  Contribuinte (Op Log sem Insc Est)" (`ganlib4.prg:72495-72500`, DMND0001872, 30/11/25).

### Regra LGPD — idade mínima do cliente (funções `LGPD_IdadeMinima` / `LGPD_DTN_EhValida`, `ganlib5.prg:46803-46855`)

- A idade mínima é **parametrizada por régua** `_PPM_663_IDADEMIN` (não hardcoded) — `LGPD_IdadeMinima()`
  simplesmente lê e converte esse valor (`ganlib5.prg:46804-46811`).
- `LGPD_DTN_EhValida(cPessoa, dDataNasc)`: só se aplica a Pessoa Física com data de nascimento
  preenchida; para qualquer outro caso (PJ, ou data vazia) a validação é considerada automaticamente
  válida (`ganlib5.prg:46821`). Quando aplicável, a idade é calculada com cuidado para evitar erro de
  arredondamento por ano bissexto: em vez de dividir a diferença de dias por 365,25, compara-se
  diretamente ano corrente vs. ano de nascimento, e se a diferença for exatamente igual ao mínimo,
  compara-se mês/dia atual com mês/dia do aniversário (`ganlib5.prg:46824-46832`, comentário do autor
  explicando explicitamente o motivo do cuidado extra).
- `postCustomer` aplica esta regra: PF sem data de nascimento é rejeitada com `"LGPD - Data de
  nascimento em branco"`; PF com data de nascimento que resulte em idade inferior ao mínimo é rejeitada
  com `"LGPD - Nao e permitido cliente menor de <idade mínima> anos"` (`api-customer.prg:901-914`).
- Mesma regra é aplicada na consulta (`getCustomer`) quando os parâmetros de busca incluem `personType`
  e `dateBirth` explicitamente (`api-customer.prg:76-78`).

### Controle de acesso a alteração de cadastro — LGPD (`permite_alterar_clientes`, `ganlib6.prg:1614-1644`)

- **Kill-switch por data**: a validação de permissão só entra em vigor a partir da data configurada na
  régua `_GOLIVELGPD`; antes dessa data, a função sempre retorna "permitido", qualquer que seja o
  usuário (`ganlib6.prg:1623-1625`).
- Após o go-live, o usuário só pode alterar cadastro de cliente se seu **grupo de acesso** (`GANSENHA.SGRP`)
  estiver na lista configurada na régua `_CAD_CLI_GRUPO` (`ganlib6.prg:1630`).
- Para alterar **campos sensíveis** (parâmetro `lSensiveis`), adicionalmente o **cargo** do usuário
  (`GANSENHA.SCARGO`) precisa estar na lista da régua `_CAD_CLI_CARGO`; do contrário, mesmo estando no
  grupo correto, a alteração de dados sensíveis é negada (`ganlib6.prg:1632-1636`).
- Mensagem ao usuário quando negado: `"Conforme Lei LGPD usuario sem permissao de alteracao !"`
  (`ganlib6.prg:1641`).

### Área de staging "SERCON" e `PosicionaClienteCPF` (`ganlib5.prg:20072-20180`)

Existe uma segunda área/tabela de clientes chamada **SERCON**, usada como um espelho/staging de
`SCADGER` (mesma estrutura, alias diferente: `aSerconGer`, `aSerconGere`, `aSerconGerc`). A função
`PosicionaClienteCPF` é chamada por praticamente todo fluxo de cadastro de cliente (API, RM não, mas
LC/Wedding List sim) e faz o seguinte:

1. Primeiro remove de `SCADGER` (produção) qualquer registro "lixo" com o mesmo CPF/CNPJ que tenha o
   campo Nome vazio (considerado registro incompleto) (`ganlib5.prg:20084-20106`).
2. Se não encontrar cliente válido em produção, busca em SERCON. Se encontrar múltiplas ocorrências
   válidas do mesmo CPF/CNPJ em SERCON (`nCountSercon != 1`), **não copia nada** — só copia quando há
   exatamente uma ocorrência não-"CONSUMIDOR" (`ganlib5.prg:20118-20131`).
3. Adicionalmente, mesmo tendo achado exatamente um registro por CPF/CNPJ, o código verifica se o
   `RCOD` daquele registro SERCON é único dentro do próprio SERCON (`nCountRcod == 1`) antes de copiar
   — proteção redundante contra dados inconsistentes na base de staging (`ganlib5.prg:20134-20148`,
   comentário "Harold [IBM Bob] - 24662 - Levantamento e validação de cadastro de cliente no SERCON").
4. Quando aprovado, copia o registro completo (cliente + endereços de entrega + e-mails) de SERCON
   para produção via `_COPYREG(...)` (`ganlib5.prg:20150-20161`).

**[INFERÊNCIA]**: A existência dessa dupla validação de unicidade (uma vez por CPF/CNPJ, outra por
RCOD) sugere que a base SERCON historicamente teve problemas de duplicidade/dados inconsistentes,
motivando essas salvaguardas defensivas adicionadas posteriormente (nomes de desenvolvedor/data no
comentário indicam correção pontual de 2026-08-21).

### CNPJ Alfanumérico

Diversos pontos do código (`bloqueia_cliente.prg:34`, `desbloqueia_cliente.prg` implicitamente,
`api-customer.prg:62,159,816`, `ganlib4.prg:61959`) foram alterados recentemente (comentários "DMND0002149
- CNPJ ALFANUMERICO", datados de maio/junho de 2026) para suportar o novo formato de CNPJ alfanumérico
definido pela Receita Federal, usando a máscara `PictCNPJ(.T., 15)` em vez de picture numérica fixa.
**[INFERÊNCIA]**: esta é uma mudança regulatória relativamente recente sendo absorvida em múltiplos
pontos do sistema — vale conferir se todos os pontos de validação de CNPJ (inclusive os não cobertos
neste levantamento) foram migrados.

---

## Integração de Cadastro de Cliente via MarketPlace/Site (`receive_customer_web.prg`)

Este processo é um daemon (`Function Main`) que consome mensagens de uma fila MQ (IBM MQ) contendo
cadastros de clientes vindos do canal e-commerce/MarketPlace, e persiste no GAN.

- **Kill-switches operacionais**: o processo se encerra (`Close_Customer_Proc`) se o sistema estiver em
  modo de manutenção (`GanBloqueado()`), se o horário atual estiver dentro da janela de pausa
  configurada na régua `_ESB_CUSTOMER_PAUSA`, ou se o parâmetro `_ESB_PROC_CUSTOMER` não estiver com
  valor `"TRUE"` (`receive_customer_web.prg:145-148,259-267`). Também aborta se a conexão com o Oracle
  cair (`Check_Conexao_Oracle()`, linha 272-275).
- **Controle de reprocessamento (`BCOUNT`)**: cada mensagena tem um contador de tentativas de
  processamento (`nBCount`) fornecido pelo próprio MQ; o limite máximo de tentativas é parametrizado
  pela régua `_ESB_BCOUNT_MAX` (default 3) — se excedido, a mensagem é retirada da fila mesmo sem
  sucesso e reportada como erro `1001` ("Excedeu Limite de Processamento") (`receive_customer_web.prg:231-233,356-407`).
- **Parsing rígido da mensagem**: o payload é um formato posicional customizado com tags `[H]`
  (cabeçalho, 5 campos) e `[CLI]` (dados do cliente, 34 campos, com tolerância para 33 campos por
  compatibilidade retroativa — nesse caso o campo `Sexo` ausente é completado com espaço)
  (`receive_customer_web.prg:591-603`). Qualquer divergência de contagem de campos gera erro código
  `CLIEN-1011/1012/1013/1014` e a mensagem inteira é rejeitada (não processa parcialmente).
- **Validação de CPF/CNPJ**: prioriza CPF; se CPF vazio, tenta CNPJ; se ambos vazios, erro
  `CLIEN-1015` ("CPF/CNPJ NAO INFORMADO") e o registro individual é descartado, mas o loop **continua**
  processando o próximo cliente da mesma remessa (`receive_customer_web.prg:748-768,834-836` — na
  verdade `Exit` é chamado ao encontrar `!lMensagemOK`, então **um erro em um item aborta o
  processamento dos itens restantes da mesma mensagem** — releitura de `GravaMSG_Customer`
  confirma `Exit` seguido por `Return lMensagemOK` sem continuar o `For`).
- Se o RG/documento adicional (`CLI_OtherDoc`) não vier preenchido, é automaticamente definido como
  `"ISENTO"` (`receive_customer_web.prg:639-641`).
- A gravação real delega para a mesma função central `CadastraClienteSitexGAN` descrita acima
  (`receive_customer_web.prg:778-812`), passando `lAlteraEnderecoEntrega := .F.` (ou seja, cadastro via
  MarketPlace **nunca** sobrescreve o endereço de entrega de um cliente já existente).
- Após a gravação bem-sucedida, o `SCADGER->RSTATUS` é forçado para `"L"` (Liberado) e a Inscrição
  Municipal é preenchida com o número de SUFRAMA informado, ou `"ISENTO"` se vazio
  (`receive_customer_web.prg:819-830`, comentário "PPM318-Seller-Panegassi").

---

## Cadastro de Fornecedor via integração SAP (`gera_cadas.prg`)

Este processo em lote lê arquivos de texto (layout posicional delimitado por `|`) exportados pelo SAP
(`cad*.txt`) contendo dados cadastrais de clientes/fornecedores/transportadoras que precisam ser
criados/atualizados no GAN, dispara consulta de idoneidade cadastral ao **SERASA/Receita
Federal/Sintegra/SUFRAMA** (via classe `ConsultaConfieGeral`) e grava o resultado.

### Classificação do cadastro por "Grupo" (`checa_dados`, `gera_cadas.prg:902-1132`)

- O campo `TIPO_PESSOA` do arquivo SAP (ex.: `"Z210"`, `"Z220"`, `"Z140"`) é comparado contra uma lista
  configurável na régua `_CADASTRO_GRUPO`, que mapeia grupo → letra de prefixo do `RCOD` a ser gerado e
  se é PF ou PJ obrigatório (`gera_cadas.prg:906,933-956`). O grupo `"Z210"` é hardcoded como um caso
  especial "checklist" que **nunca** dispara consulta ao SERASA (`lConsultaSerasa := .f.`, linha 920/924).
- Se o grupo exigir PF mas não vier CPF, ou exigir PJ mas não vier CNPJ, o cadastro é rejeitado com
  mensagem indicando exatamente qual documento faltou (`gera_cadas.prg:938-952`).
- **Geração de novo código GAN quando não veio código do SAP** (`cCodGan` vazio → cliente novo):
  - Primeiro verifica se já existe um transacionador com o mesmo CGC no GAN; se sim e a IE informada
    pelo SAP for igual à já cadastrada (ou ambas "isento"), **reaproveita o código existente** em vez
    de criar um novo (`gera_cadas.prg:1002-1024`).
  - Só dispara nova consulta ao SERASA se o prazo de validade da última consulta já tiver vencido
    (`ver_prazoconsulta()`, ver abaixo) — economiza chamadas à consulta externa.
  - Se realmente for cliente novo, gera o próximo número sequencial daquela letra de prefixo
    (`gera_cadas.prg:1027-1071`), com trava de segurança se ultrapassar 999998 (limite de 6 dígitos):
    > `"Comunique ao seu Suporte Tecnico de TI, para alterar a LETRA do cadastro"`.
- **Quando veio código GAN do SAP** (atualização): se o código informado não existir no GAN, retorna
  erro dizendo que o código não foi identificado, e adicionalmente informa (se encontrado) a qual outro
  código aquele CNPJ está de fato vinculado — ajuda de diagnóstico para a equipe de cadastro
  (`gera_cadas.prg:1074-1082`). Se o CNPJ do SAP for diferente do CNPJ já cadastrado sob aquele código
  GAN, a atualização é recusada (`gera_cadas.prg:1087-1092`) — **o CNPJ nunca é sobrescrito por essa
  rotina em um cadastro existente**, apenas comparado.

### Regra de repetição de consulta SERASA (`ver_prazoconsulta`, `gera_cadas.prg:1135-1162`)

- Válido apenas se o régua-controle correspondente **não** estiver setado como `999` (valor sentinela
  que **desativa** a consulta periódica): `ValidadeConsSerasaPF` para pessoa física,
  `ValidadeConsSerasaPJ` para jurídica (default 30 dias se zero/ausente) (`gera_cadas.prg:1138-1143`).
- **Transacionadores da própria Fast Shop (`RCOD` iniciado por `"U"`) nunca disparam consulta**
  (`gera_cadas.prg:1148-1150`).
- Dispara nova consulta se: (a) passou o número de dias configurado desde a última consulta, **ou**
  (b) o cliente é PJ **e** está atualmente com `RSTATUS = "B"` (Bloqueado) **e** a data daquele bloqueio
  é anterior à data configurada na régua `_DTNFE` — ou seja, existe uma **data de corte** a partir da
  qual bloqueios antigos passam a ser periodicamente reavaliados (`gera_cadas.prg:1144-1157`).

### Máquina de estados de cadastro de Fornecedor/Transacionador — campo `SCADGER->RSTATUS`

Confirmada explicitamente em `gera_cadas.prg:610-611` como um array de siglas e descrições usadas no
arquivo de retorno ao SAP:

| Código | Significado |
|---|---|
| `L` | Liberado |
| `I` | Inidôneo |
| `N` | Inativo |
| `V` | Vencido |
| `B` | Bloqueado |

Transições relevantes encontradas em `aplicarRetSerasa` (`gera_cadas.prg:353-574`) — esta função
interpreta o retorno da consulta ao SERASA/Receita Federal e decide o novo `cStatus`:

- **IE informada não existe no Sintegra** → `cStatus := "B"` (Bloqueado), mesmo que a IE seja
  formalmente válida — trata-se de divergência entre o cadastro e a base pública (`gera_cadas.prg:396-402`).
- **IE informada é diferente da já cadastrada para aquele fornecedor**:
  - Se a IE informada já pertence a **outro código** deste mesmo fornecedor (mesmo CNPJ, código GAN
    diferente) → bloqueia com mensagem citando o(s) outro(s) código(s) (`gera_cadas.prg:427-439`).
  - Se a IE do GAN atual não é válida no Sintegra e a nova IE é válida → **aceita a atualização**
    (`lRet := .t.`, linha 441-442).
  - Se a IE do GAN é válida e diverge da nova → bloqueia (`gera_cadas.prg:443-448`).
- **Situação cadastral da IE não homologada pela Secretaria da Fazenda** → status recebe `"I"`
  (Inidôneo) e **depois é sobrescrito para `"B"`** na mesma execução (linhas 456-458 e 470-471) —
  **[comportamento suspeito preservado]**: o código atribui `cStatus := "I"` e, duas linhas depois,
  `cStatus := "B"`, tornando a primeira atribuição sempre descartada; ou seja, na prática **o status
  `"I"` (Inidôneo) nunca é persistido a partir deste ponto do fluxo**, apesar de existir na tabela de
  siglas e de haver um comentário no código dizendo que "quando bloqueado com o tipo I - Inidôneo, o
  sistema deverá liberar o cadastro" (`gera_cadas.prg:507-508`) — sugerindo que a intenção original era
  distinguir Inidôneo de Bloqueado, mas uma alteração posterior unificou os dois no mesmo valor `"B"`.
- **Receita Federal não valida o CPF/CNPJ** (situação cadastral não OK) → `cStatus := "I"`
  (`gera_cadas.prg:481-487`) — este é o único caminho onde `"I"` realmente sobrevive até o fim da
  função (não há um `"B"` subsequente sobrescrevendo, ao menos não nesse trecho específico).
- **CPF/CNPJ não encontrado pela Receita Federal** (erro `XML_ST_ERRO_CPF_CNPJ`/`ERR_200`/`ERR_997`/
  `ERR_998`/`ERR_999`) → `cStatus := "B"` e o cadastro **não é processado** (`gera_cadas.prg:511-521`).
- **Timeout ou erro de comunicação com o serviço de consulta** (`XML_ST_ERR_INDEF`,
  `XML_ST_TIME_OUT`, `XML_ST_ERRO_APLIC`, `XML_ST_ERRO_FORMATO`, `XML_ST_ERR_AUTENTICA`,
  `XML_ST_ERR_INET`, `XML_ST_ARQ_OUTRO_DOCTO`) → `cStatus := "B"`, e se o cliente **já existia**
  (não é novo), o status anterior do próprio `SCADGER->rstatus` é preservado em vez do novo `"B"`
  calculado (`gera_cadas.prg:523-536,541-545`) — ou seja, falha de comunicação nunca degrada o status
  de um fornecedor já ativo, só bloqueia clientes novos.
- Caso genérico não tratado (`Otherwise`) → `cStatus := "B"` (`gera_cadas.prg:537-538`).
- Sempre que o status final calculado não for `"L"`, a rotina marca a consulta como cancelada/bloqueio
  (`oXml:lBloqueio := .T.`, `oXml:lCancel := .T.`) e a gravação em `SCADGER` **não ocorre** para aquela
  execução (o retorno `lRet := .f.` interrompe o fluxo antes de chegar em `grava_cad`)
  (`gera_cadas.prg:551-571`) — ou seja, quando bloqueado, o sistema apenas devolve uma notificação de
  erro ao SAP (arquivo `retfo01-*.txt`), sem alterar o cadastro existente no GAN.

### Persistência do cadastro (`grava_cad`, `gera_cadas.prg:603-812`)

- Se o CEP do SAP não for localizado na base DNE local, a rotina **assume o CEP retornado pela consulta
  Receita Federal/SERASA** (via `oXml:cep`) em vez de rejeitar o cadastro, e apenas loga um aviso
  (`gera_cadas.prg:614-621`).
- Tipo de pessoa é redeterminado (novamente) pelo tamanho do documento sem máscara (>11 dígitos = PJ),
  igual à regra já vista em `CadastraClienteSitexGAN` (`gera_cadas.prg:664-671`).
- **Flag de integração SAP** `SCADGER->RSAP` é setado como `"S"` se o `RCOD` começar com `"F"` ou `"T"`
  (Fornecedor ou Transportista), e `"N"` para qualquer outro prefixo (`gera_cadas.prg:672-677`) — a
  fonte da verdade sobre "este cadastro é gerenciado pelo SAP" é a **letra do prefixo do código**, não
  um flag independente de origem.
- Se o `TIPO_PESSOA` do SAP for `"Z140"` (transportadora), o cadastro é automaticamente marcado como
  monitorado (`RMONITORA := .T.`) (`gera_cadas.prg:710-712`).
- Um trecho de código que forçaria bloqueio comercial (`RBLOQ`) sempre que o status calculado não fosse
  `"L"` está **comentado/desativado** (`gera_cadas.prg:713-716`) — **[comportamento suspeito
  preservado]**: intenção documentada no próprio código (`//if cStatus != 'L' ... scadger->rbloq :=
  .t. //bloqueio para compras`) mas efetivamente desligada; hoje `RSTATUS` e `RBLOQ` são geridos de
  forma independente nesta rotina.
- **Cadastro de fornecedor de compras (`JCADFOR`)**: apenas fornecedores cujo `RCOD` comece com `"F"`
  **e** cujo grupo SAP seja `"Z220"` (revenda) recebem um registro correspondente em `JCADFOR`
  (`gera_cadas.prg:750-758`).
- **Integração de saída (MDM)**: toda gravação bem-sucedida dispara `MDM_EnviaFornecedores(lFornNovo)`
  para sincronizar o fornecedor com o sistema de Master Data Management (`gera_cadas.prg:807-809`).
- O arquivo de retorno ao SAP (`retfo01-*.txt`) sempre inclui, entre outros campos, se o cliente está
  com `RBLOQ` ativo (`"S"`/`""`) e a descrição textual do status (via a mesma tabela `L/I/N/V/B` citada
  acima) (`gera_cadas.prg:764-767`).

---

## Bloqueio de Crédito

### Bloqueio manual em massa por CPF/CNPJ (`bloqueia_cliente.prg`)

Ferramenta de linha de comando/tela para operador bloquear um ou mais clientes digitando CPF/CNPJ
(múltiplos valores separados por `|`). Regras:

- **Kill-switch de manutenção**: se `GanBloqueado()` (sistema em manutenção), a rotina não executa nada
  (`bloqueia_cliente.prg:10-11`).
- Exige que a tabela `SCADGER` esteja disponível no alias/área especial **`"SERCON"`**
  (`TB("scadger", .F., .F., "scadger", "SERCON")`); se não disponível, aborta com mensagem
  `"Tabela de clientes SERCON nao disponivel"` (`bloqueia_cliente.prg:13-14`) — reforça que o SERCON é
  tratado como uma segunda cópia com controle de acesso próprio.
- CPF/CNPJ são normalizados removendo `.`, `-`, `/`, depois reaplicando a máscara correta conforme o
  tamanho (CPF: `999.999.999-99`; CNPJ: `PictCNPJ` alfanumérico) antes da busca (`bloqueia_cliente.prg:31-37`).
- **A operação grava em dois lugares, de forma redundante e via dois mecanismos diferentes**:
  1. Um `UPDATE` SQL direto na base (`UPDATE scadger SET rbloq = 1, rbloqm = 1, rstatus = 'C' WHERE
     rcgc = ?`) (`bloqueia_cliente.prg:4`), seguido de um `SELECT` de confirmação para checar se a
     atualização de fato aconteceu antes de considerar sucesso (`bloqueia_cliente.prg:38-48`).
  2. Um `Rec_Lock()` + atribuição direta de campos + `DbUnlock()` na visão DBF/RDD da mesma tabela
     `SCADGER` (não SQL) (`bloqueia_cliente.prg:50-61`) — que também seta os mesmos três campos
     (`RBLOQ`, `RBLOQM`, `RSTATUS`).
  **[comportamento suspeito preservado]**: a coexistência dos dois mecanismos de escrita para a mesma
  operação de negócio (um via SQL, outro via camada DBF/RDD) sugere que o GAN convive com duas vias de
  acesso à mesma tabela Oracle (SQL direto e RDD/driver DBF-sobre-SQL) e que a equipe precisou garantir
  a atualização pelas duas vias para cobrir todos os pontos do sistema que possam ler o dado de uma via
  ou de outra — não há explicação no código de por que ambas são necessárias, apenas o comentário de
  correção "DMND0001378 - Correcao Processo Bloqueio de Clientes - Reinaldo - 30/10/2023" que
  **introduziu** o `rstatus = 'C'` como parte do bloqueio (antes dessa correção, aparentemente só
  `RBLOQ`/`RBLOQM` eram setados).
- **Semântica do status `'C'`**: só é usado por esta rotina de bloqueio manual (e lido de volta por
  `ehcliente_bloq()`, ver abaixo) — é um valor de `RSTATUS` **diferente** dos valores `L/I/N/V/B` da
  máquina de estados de fornecedor vista em `gera_cadas.prg`. **[INFERÊNCIA]**: `'C'` provavelmente
  significa algo como "Cancelado"/"Congelado"/bloqueio administrativo específico (possivelmente
  relacionado a LGPD/solicitação do próprio cliente, dado que é exatamente essa condição que
  `ehcliente_bloq()` usa para impedir a API de expor os dados do cliente — ver seção de cadastro). O
  nome do campo e o valor não têm documentação explícita no código encontrado além do comentário de
  correção.
- Ao final de cada bloqueio, grava log de auditoria em arquivo texto (`LogTXT`, categoria
  `"clientes_bloqueados"`) identificando usuário e login do operador que executou o bloqueio
  (`bloqueia_cliente.prg:46-47,56-57`).

### Desbloqueio manual em massa por CPF/CNPJ (`desbloqueia_cliente.prg`)

Espelho exato da rotina de bloqueio, mas:
- O `UPDATE` SQL usado é `UPDATE scadger SET rbloq=0, rbloqm=0 WHERE rcgc=?`
  (`desbloqueia_cliente.prg:4`) — **note que esta rotina NÃO reverte o campo `RSTATUS`** (não seta
  `RSTATUS` de volta para `'L'` ou qualquer outro valor), apenas zera `RBLOQ`/`RBLOQM`
  (`desbloqueia_cliente.prg:51-52`). **[comportamento suspeito preservado]**: como o bloqueio grava
  `RSTATUS := 'C'` mas o desbloqueio não reverte esse campo, um cliente desbloqueado por esta rotina
  pode permanecer com `RSTATUS = 'C'` mesmo com `RBLOQ = 0` — uma potencial inconsistência de dados,
  a menos que outro processo (não identificado neste levantamento) seja responsável por normalizar o
  `RSTATUS` de volta. Isso é relevante porque `ehcliente_bloq()` (ver abaixo) verifica **ambas**
  as condições (`rbloq=1 AND rstatus='C'`) para considerar um cliente bloqueado — logo, tecnicamente,
  após passar por este desbloqueio, a checagem de bloqueio LGPD deixaria de considerar o cliente
  bloqueado (porque `rbloq` já é 0), mas o campo `RSTATUS` ficaria com um valor residual incorreto que
  poderia confundir outras rotinas que dependam apenas de `RSTATUS`.
- Não grava log de auditoria equivalente ao `LogTXT("clientes_bloqueados")` do bloqueio — apenas
  mensagens de tela (`MsgRodape`). **[INFERÊNCIA]**: ausência de rastro de auditoria explícito para
  desbloqueios, em contraste com bloqueios que são logados.

### Verificação central de bloqueio (`ehcliente_bloq`, `ganlib5.prg:46879-46888`)

Usada pela API de consulta de cliente (`getCustomer`) para decidir se expõe os dados. Duas formas de
uso:
- Com `cCodCli` informado: consulta direto via SQL `SELECT rcod FROM scadger WHERE rcod=? AND rbloq=1
  AND rstatus='C'` — bloqueado somente se **ambas** as condições forem verdadeiras
  (`ganlib5.prg:46883`).
- Sem `cCodCli` (usa o registro já posicionado no alias `scadger` corrente): mesma regra, aplicada em
  memória (`ganlib5.prg:46885`).
- Há um bloco de código antigo comentado (linhas 46890-46897) que fazia a mesma verificação
  navegando por índice (`dbseek`) em vez de SQL direto — substituído por uma versão mais simples/direta
  em uma revisão recente (comentário "Bruno Pereira - 28/08/2026 - Melhorias FastPRO").

### Bloqueio automático por inadimplência — recálculo periódico de crédito (`credito.prg` + `Recal_Credito_Cliente`)

`credito.prg` é o job em lote (cron) de atualização de crédito de todos os clientes. Fluxo:

1. **Reset total para o cliente "CONSUMIDOR" genérico**: antes de qualquer outro processamento, todo
   registro cujo `RNOM = 'CONSUMIDOR'` tem seu crédito zerado e desbloqueado incondicionalmente
   (`RCREDUS := 0`, `RLIMCRED := 0`, `RBLOQ := .F.`, `RBLOQ_PG := .F.`) (`credito.prg:82-91`) — este é o
   "cliente balcão"/genérico usado para vendas sem cadastro específico, que nunca deve acumular
   pendência.
2. **Seleção de quem precisa recálculo**: para reduzir custo de processamento, o job monta uma tabela
   temporária (`tmp_tcrec`) contendo apenas títulos a receber (`TCREC`) em aberto (`RBAIX = 0`), com
   mais de 60 dias de atraso na tabela de referência (`RTAB > '60'`), valor positivo (`RVAL > 0`), cuja
   condição de pagamento **não esteja na lista de exceção** da régua `_CARFIN` (join com `GANREGUA`
   filtrando `RVAR='_CARFIN'`) (`credito.prg:98-109`). Só os clientes que aparecem nessa lista têm
   `Recal_Credito_Cliente()` chamada — clientes sem título vencido relevante não são recalculados no
   job em lote (mas o valor de crédito deles não muda, então não há necessidade).
3. **`Recal_Credito_Cliente` (`ganlib2.prg:67709-67911`)** — o cálculo em si:
   - **Cliente "CONSUMIDOR" nunca é recalculado por esta função** (mantém-se zerado) — dupla garantia
     com o passo 1 (`ganlib2.prg:67742`).
   - Soma-se em `nValorCredito` o valor em aberto (`RVAL - RVALPG + RJUR - RDESC`) de todos os títulos a
     receber do cliente que atendam simultaneamente: não baixados, condição de pagamento não isenta
     (`FCondPag_codigo`), tabela de referência `> '60'`, valor positivo (`ganlib2.prg:67749,67774,67787,
     67804`).
   - **Gatilho de bloqueio por atraso de pagamento** (`lBloqPgto`): setado como verdadeiro se **qualquer**
     um desses títulos estiver vencido há mais de 1 dia (`rdtvenc < Date() - 1`)
     (`ganlib2.prg:67752-67754,67777-67779,67790-67792,67807-67809`) — ou seja, **um único título
     vencido há mais de um dia já é suficiente para acionar o bloqueio de pagamento**, independentemente
     do valor.
   - Adicionalmente, contas a pagar (`TCF`) com determinados códigos de baixa (`WBCO = 88`, `89`, ou
     `> 93`) ou com flag `WFLAG > 0` também acionam `lBloqPgto := .t.` (`ganlib2.prg:67831-67833,
     67844-67846`) — **[INFERÊNCIA]**: esses códigos numéricos de `WBCO` provavelmente representam
     motivos específicos de baixa como "devolvido"/"protestado"/"não localizado", mas o significado
     exato de cada código não foi encontrado documentado nos arquivos analisados.
   - Compromissos de compra (pedidos com tabela de condição `> '60'`, ainda não faturados via
     `PedJaFaturado`) também somam ao valor de crédito utilizado (linhas 67862-67891) — ou seja, o
     "crédito usado" (`RCREDUS`) reflete não apenas dívida já formalizada (títulos a receber) mas
     também **compromissos futuros de compra ainda não faturados**.
   - `nValorCredito` nunca é negativo (se o cálculo resultar negativo, é zerado) (`ganlib2.prg:67893`).
   - **A gravação só ocorre se algo mudou** (`nValorCredito <> scadger->rcredus .or.
     scadger->rbloq_pg <> lBloqPgto`), evitando updates/locks desnecessários em massa
     (`ganlib2.prg:67896`).
   - **Campo `RBLOQ_PG` (bloqueio de pagamento) é distinto de `RBLOQ` (bloqueio geral/manual)** — o
     cálculo automático de inadimplência nunca altera `RBLOQ` diretamente, apenas `RCREDUS` e
     `RBLOQ_PG`. O bloqueio "geral" (`RBLOQ`) usado por `bloqueia_cliente.prg` é uma ação administrativa
     separada, tipicamente ligada a consulta SERASA/SPC (ver próximo item) ou a bloqueio manual/LGPD.
4. **Reavaliação de bloqueio por consulta SPC/SERASA/TELECHEQUE** (`credito.prg:155-337`, roda depois do
   recálculo de crédito, sobre todos os clientes com `RBLOQ = 1`, ordenados por CGC): usa uma segunda
   tabela `SCADGERB` que guarda textos livres de ocorrência (`BTXT1..BTXT5`) contendo marcadores como
   `"SCP-TELECHEQUE"` e `"SCP-SERASA"`:
   - Se o cliente tiver essas ocorrências registradas em `SCADGERB` e a consulta à tabela `SPCONSUL`
     (ou legado `SPC`) indicar status "0" (limpo) para aquele CPF/CNPJ, as ocorrências correspondentes
     são **removidas do texto** (`REPL &xx WITH ""`); se depois de removidas restar menos de 2
     caracteres de texto de ocorrência, o registro em `SCADGERB` é **excluído** e o cliente é
     **desbloqueado** (`RBLOQ := .F.`) (`credito.prg:190-209`).
   - **Se o cliente não tiver nenhuma ocorrência em `SCADGERB` e for Pessoa Física** (`RPESSOA == "F"`),
     o bloqueio (`RBLOQ`) é reavaliado dinamicamente com base em **se ele tem algum pedido faturado sob
     a tabela de preço `"73"`** (`FCARPED.CTAB = "73"`, com suporte tanto à versão Oracle via
     `QueryH` quanto à versão DBF legada via `DbSeek`) — se tiver, `RBLOQ := .T.`; se não tiver,
     `RBLOQ := .F.` (`credito.prg:211-249`). **[INFERÊNCIA]**: a tabela de preço `"73"` provavelmente
     identifica um tipo de venda associado a um programa/parceria que exige bloqueio de crédito
     padrão (ex.: crédito consignado, parceria financeira) — o significado exato de `CTAB = "73"` não
     está documentado no código analisado, mas o padrão de uso (comparação com constante `"73"`
     também aparece em `Recal_Credito_Cliente`? Não; é específico deste trecho) sugere ser uma tabela
     de vendas de importância especial para o controle de crédito.
   - Este bloco só altera `RBLOQ` se o valor calculado (`lk`) for **diferente** do valor atual
     (`If lk == scadger->rbloq: Loop`) — evita updates redundantes (`credito.prg:238-240`, comentário
     "DMND0001378 - Processo de Bloqueio de Clientes - 26/01/2024").
5. **Limpeza de cadastros incompletos/órfãos** (parte final de `credito.prg`, linhas 366-476): todo
   registro de `SCADGER` sem nome (`RNOM` vazio/nulo) é avaliado; se também não tiver código, é
   excluído diretamente. Se tiver código mas não tiver nenhuma movimentação associada em nenhuma das
   tabelas transacionais verificadas (`FCARPED`, `FRSAID`, `FRSERV`, `FRSERV_TMP`, `FCPED_AT`, `CF`,
   `TCREC`, `TCTP` — nesta ordem de prioridade), é considerado "lixo" e removido via
   `ApagaCLiente(rcod, "credito")`; se tiver qualquer movimentação, é apenas listado em um relatório
   impresso (`xscadger.txt`) para revisão manual — o job **nunca exclui automaticamente** um cadastro
   com histórico de movimento, mesmo sem nome (`credito.prg:387-424`).

---

## Bloqueio de Venda/Faturamento em Operação Interestadual ("Interest") — `ganlib4.prg`

Um conjunto de regras específico bloqueia venda ou emissão de nota fiscal quando a operação é
interestadual (UF de origem da filial ≠ UF de destino do cliente) e o cliente não é contribuinte:

- `BloqVendaInterest(cUFOrig, cUFDest, lFaturamento, cFilial)` (`ganlib4.prg:61715-61733`): verifica se
  o par UF origem/destino está na lista configurada por régua (`_BLOQVENDAINTEREST` para venda,
  `_BLOQFATINTEREST` para faturamento). **Exceção hardcoded**: filial `"6V"` saindo de `"MG"` para
  `"RJ"` ou `"SP"` nunca é bloqueada, independentemente do parâmetro de régua
  (`ganlib4.prg:61727-61731`, comentário "CD EXTREMA").
- `BloqFatInterest(nEmp, cFil, nPed, cTab, ...)` (`ganlib4.prg:61737-61810`): regra completa aplicada
  no faturamento de um pedido específico. Não se aplica a pedidos de Lista de Casamento (`cTab = "LC"`)
  (`ganlib4.prg:61779`). Bloqueia apenas se **todas** as condições forem verdadeiras: é operação
  interestadual (UF origem ≠ UF destino calculado a partir do endereço de entrega em `SCADGERE`/`SCADCID`),
  o cliente **não** é contribuinte (`IsContribuinte`), o par UF está na lista de régua
  `_BLOQFATINTEREST`, **e** o cliente não está na lista de exceção ativa (`BloqCliInterest`)
  (`ganlib4.prg:61792-61797`). A mesma exceção hardcoded da filial `"6V"`/`"MG"` se aplica aqui também
  (`ganlib4.prg:61801-61804`).
- `BloqCliInterest(cCodCli)` (`ganlib4.prg:61842-61860`): consulta a tabela `LIB_CLI_INTEREST` — se o
  cliente estiver cadastrado ali com `SITUACAO = 'A'` (Ativo), ele **fica isento** do bloqueio
  interestadual, mesmo que as demais condições de bloqueio se apliquem. Essa checagem inteira só é
  aplicada a partir da data configurada na régua `_ATIVABLOQCLI` — antes dela, a função sempre retorna
  "sem restrição" (`ganlib4.prg:61849`).

---

## Bloqueio por Condição de Pagamento (Cartão/Crédito comercial)

- `EhCondicaoCCredito(cCondPgto, ...)` (`ganlib2.prg:75494-75535`): determina se uma condição de
  pagamento é do tipo "cartão de crédito" (`TCPG_VEN.VCC`). Trata o caso especial de condição `"ZZ"`
  (pagamento múltiplo/combinado), em que verifica até 4 sub-condições (`FCPGMULT.PCPG1..PCPG4`) — se
  **qualquer uma** delas for cartão, a condição combinada inteira é considerada cartão.
- `isCondPagBloq(cCondPag)` (`ganlib6.prg:19622-19623`): checa se a condição de pagamento está na lista
  configurada por régua `_BLOQ_EXPED_CONDPAG` — usada, por exemplo, para inserir automaticamente um
  registro em `BLOQ_EXPEDICAO` com status `"Bloqueado"` quando uma NF é gerada com condição de
  pagamento sensível a "Concessão de Crédito" (`AtualizaCredConcVendasComNF`, `ganlib6.prg:17369-17380`),
  desde que o tipo de documento **não** seja Manifesto de Frete (`STIPDOC != "MF"`).
- `Ver_Bloq_Cond_Pag(cFilial, cCondPag, ...)` (`ganlib5.prg:30195-30264`): regra composta de bloqueio de
  expedição por condição de pagamento — só bloqueia se **ambos** os seguintes forem verdadeiros: (a) a
  condição de pagamento individual (ou, no caso de `"ZZ"`, qualquer uma de suas 4 sub-condições) está
  marcada como `VBLOQUEADO = 'S'` em `TCPG_VEN`; **e** (b) a filial atual está na lista de filiais com
  bloqueio ativo (régua `_ATIVAR_BLOQ_CONDP`, que aceita também o valor especial `'TT'` para "todas as
  filiais"). Excecões: condição `"LJ"` nunca bloqueia (regra explícita "REQ.2023-09"); se qualquer uma
  das sub-condições de serviço vinculadas (`aCpgtoServ`) estiver marcada como `VBLOQUEADO = 'N'` e não
  for `"LJ"`, o bloqueio calculado é **revertido** (`lReturn := .F.`) mesmo que as condições acima
  indicassem bloqueio (`ganlib5.prg:30248-30255`).
- `IsCondConcessaoCredito(cCondPagto)` (`ganlib6.prg:17328-17336`): flag simples que consulta
  `TCPG_VEN.VCREDCONC = 'S'` — identifica condições de pagamento que envolvem "Concessão de Crédito"
  (financiamento direto pela loja), usadas pelo módulo `DMND0002052` (Concessão de Crédito, 2026) para
  gerar parcelas em `CREDCONC_VENDAS` e liberação/bloqueio de expedição por aprovação de crédito
  (tabela `BLOQ_EXPEDICAO`, com campos `STATUS`, `USER_LIB`, `DATA_LIB` — sugerindo um fluxo de
  aprovação manual por um usuário, embora a tela/rotina de liberação não tenha sido localizada nos
  arquivos analisados neste levantamento) **[INFERÊNCIA sobre existência de alçada]**.

---

## Integração de Cadastro com o sistema RM (`cad_func_rm.prg`)

Este processo importa arquivos CSV (`func_rm*.csv`, ponto-e-vírgula) exportados pelo sistema de RH
**TOTVS RM**, contendo dados de **funcionários e vendedores** (não clientes/fornecedores externos) para
criação/atualização de login e cadastro básico em `SCADGER`/`GANSENHA`. É a via de entrada que gera
códigos com prefixo `"V"` (vendedor) ou `"G"` (funcionário/geral) descrita na seção inicial deste
documento.

- **Kill-switch de manutenção**: se existir o arquivo `gan.bloq`, a rotina não processa nada e apenas
  loga `"Programa nao Executado : cad_func_rm.prg"` (`cad_func_rm.prg:168-171`).
- **Layout rígido**: espera exatamente 81 colunas por linha (`TOTAL_COLUNAS`); qualquer arquivo ou linha
  fora desse layout gera erro de layout e a linha/arquivo é marcado como erro, sendo movido para uma
  pasta de erro ao final (`cad_func_rm.prg:96-102,290-313`, extensão final `.err` vs `.ok`).
- **Tratamento diferenciado para funcionário demitido**: se a coluna de data de demissão vier
  preenchida, a rotina não faz a validação cadastral completa — apenas grava a saída da interface de
  confirmação marcando `"DEMITIDO"` no lugar do nome abreviado, sem alterar o cadastro
  (`cad_func_rm.prg:324-357`).
- **Validações obrigatórias campo a campo** (cada uma com mensagem própria, todas cumulativas — o
  processamento da linha inteira é abortado (`loop`) se qualquer uma falhar): letra identificadora
  (`V` ou `G`) informada; código de cargo (`FUN_COD_FUNCAO`) deve existir em `RHCADCARGO`; nome; nome
  reduzido; endereço; bairro; CEP; número; telefone (formatado e validado por `TelefoneValido`);
  tipo de pessoa; CPF (formatado por `Format_cpf` e não vazio); documento de identificação (validado
  por `valida_rg`, a mesma função usada no cadastro de cliente); data de nascimento; sexo; origem do
  documento; estado civil; número de crachá (`cad_func_rm.prg:360-598`).
- **Resolução de conflito crachá vs. código**: se o número de crachá informado já existir em `GANSENHA`
  mas associado a um `SCODIGO` diferente do informado na interface, a linha é rejeitada com
  `"Codigo do GAN nao corresponde ao usuario"` (`cad_func_rm.prg:623-631`). Se o crachá não for
  encontrado, tenta localizar por nome completo (ordem 6 de `GANSENHA`) como fallback antes de decidir
  que é um funcionário realmente novo (`cad_func_rm.prg:635-663`).
- **Geração de novo código** segue a mesma convenção de letra+sequência já descrita: `"V"` para novos
  vendedores, `"G"` para novos funcionários administrativos, reaproveitando o código existente em caso
  de atualização — e gerando um **novo código de vendedor** (mantendo o código antigo mapeado em
  `SCADGERSAP.VALIDCOD/VIRTUALCOD`) quando um funcionário que já existia passa a ser vendedor
  (`cad_func_rm.prg:745-786`).
- **Todo o restante dos campos do funcionário** (endereço de cobrança/entrega, RG, sexo, estado civil,
  data de admissão, etc.) é copiado 1:1 do arquivo CSV para os respectivos campos `R*` de `SCADGER` na
  função `Grava_SCadGer` (`cad_func_rm.prg:903-986`) — praticamente todos os campos booleanos (`RBLOQ`,
  `RBLOQ_PG`, `RSITE`, `RME`, `RAJUSTE`, `RBLOQM`, `RMONITORA`) são derivados de uma string vinda do CSV
  onde o valor `"F"` mapeia para falso e qualquer outro valor não vazio mapeia para verdadeiro — ou
  seja, o RM controla remotamente até o bloqueio (`RBLOQ`) de um funcionário/vendedor via este arquivo
  de interface (`cad_func_rm.prg:942,949,956-957,959,961,971`).
- **Efeito colateral em `GANSENHA`**: toda gravação de funcionário sincroniza também `GANSENHA`
  (nome, cargo, se é vendedor define `SGRP := "VENDEDOR"`, código, cargo RH e número de crachá), criando
  o usuário de acesso ao sistema (com senha inicial fixa `"FAST"` criptografada) se ele não existir
  ainda (`cad_func_rm.prg:793-807`).
- **Notificação de erro por e-mail**: qualquer inconsistência de linha é acumulada e, ao final do
  processamento de cada arquivo, é gerado um relatório `.csv` de discrepâncias e disparado e-mail
  (`Grava_Excel`/`chama_email`, `cad_func_rm.prg:995-1050`).

---

## Cadastro de Cliente via Lista de Casamento (`weddinglistregistration.prg` / `monitorlc.prg` / `lcasam.prg`)

Estes três arquivos implementam o mesmo padrão de cadastro de cliente ("noivo"/"noiva") por três canais
diferentes (API MQ do site novo, monitor legado de fila e tela interativa de digitação), todos
convergindo para as mesmas funções auxiliares (`PosicionaClienteCPF`, `CodCliLC`, `GravaDadosGan`, em
`ganlib3.prg` e `ganlib5.prg`).

### Regra de uma Lista em aberto por CPF (`PermiteCadNoivosLC`, `ganlib3.prg:48114-48170+`)

- Antes de aceitar o cadastro de uma nova Lista de Casamento, verifica-se, para **cada um** dos dois
  noivos separadamente, se o CPF já está associado (como noivo ou noiva) a alguma lista com
  `BSITUACAO != 5` (`5` = lista inativa, a única situação que permite nova lista)
  (`ganlib3.prg:48138-48158`). Se algum dos dois já tiver lista ativa, o cadastro da nova lista é
  recusado com mensagem citando qual dos dois (Noivo/Noiva) e o número da lista em conflito
  (`weddinglistregistration.prg:389-398`).

### Criação/reaproveitamento de cadastro de cliente (`wlr_ValidCustReg`, `weddinglistregistration.prg:898-966`, e equivalentes em `monitorlc.prg:1557-1607` / `lcasam.prg:4460-4562`)

- Sempre tenta primeiro localizar o CPF via `PosicionaClienteCPF` (a mesma função central usada pela
  API REST de cliente, incluindo a busca na área SERCON descrita anteriormente).
- Se **não** encontrar, gera um novo código com prefixo `"I"` (Internet) via `CodCliLC()`
  (`ganlib3.prg:48204-48303`), que faz busca sequencial por `dbseek`/SQL do maior `RCOD` já usado com
  aquele prefixo e soma 1, com a mesma trava de segurança de limite de 999998 vista em outras rotinas
  de geração de código.
- Se encontrar, **reaproveita o código de cliente já existente** — mas mesmo assim chama
  `GravaDadosGan` de novo, **sobrescrevendo endereço de cobrança e de entrega** do cliente já
  cadastrado com os dados vindos da lista de casamento atual (`weddinglistregistration.prg:938-963`).
  **[comportamento suspeito preservado]**: diferente do fluxo de API REST (`postCustomer`/
  `CadastraClienteSitexGAN`), que só atualiza o endereço de entrega se estiver vazio ou se
  explicitamente solicitado, o fluxo de Lista de Casamento **sempre** sobrescreve os três blocos de
  endereço (principal, cobrança, entrega) de um cliente já existente, mesmo que ele já tivesse endereço
  cadastrado — um comentário em `monitorlc.prg:1590-1592` (código comentado) mostra que havia uma
  condição anterior que só atualizava se o cadastro estivesse incompleto, e essa condição foi removida
  (ficou só comentada) por "Roberto Ribeiro PBI700000245335", tornando a atualização incondicional.
- `GravaDadosGan` (`ganlib3.prg:48309-48386+`) grava os três blocos de endereço (principal, cobrança,
  entrega) sempre com os **mesmos valores** vindos do endereço único informado na lista de casamento —
  ou seja, para clientes cadastrados por este canal, não existe distinção real entre endereço de
  cobrança e de entrega (`ganlib3.prg:48366-48381`). O limite de crédito (`RLIMCRED`) é preservado se já
  existir; caso contrário, permanece zero (`ganlib3.prg:48383`).
- A tela interativa `CadastroClienteGan()` em `lcasam.prg:4404-4562` reproduz manualmente a mesma lógica
  de geração de código `"I"+strzero(seq,6)` **duplicada em código** (não reutiliza `CodCliLC()`),
  reforçando a observação inicial de que não há uma função única e centralizada de geração de `RCOD`.
- Validações de campo na tela interativa (`lcasam.prg:4482-4507`): nome válido (`val_nome`), RG válido
  (`valida_rg`), telefone e celular válidos (`TelefoneValido`, com o parâmetro "deve finalizar" ativo),
  e e-mail validado por `ValidateEmail` — nota-se que a validação de e-mail por `veremail` está
  comentada/desativada em favor de `ValidateEmail` (comentário "RFS 36192 - Validacao de Email").

### Liberação de crédito ao concluir/cancelar Lista (`Retorna_Credito`, `ganlib4.prg:17307-17436`)

Quando um pedido da Lista de Casamento vinculado ao site é cancelado/revertido, a função devolve o
crédito que havia sido reservado: localiza a Lista pelo `BCODLST`/noivo/noiva, e para cada um dos dois
membros da lista, procura em `TCREC` um lançamento cujo campo de observação (`RINSTR`) contenha
exatamente a string `"SITE CL: " + <pedido>`, não baixado, sem transação vinculada e com valor
negativo — e se encontrar, **limpa** `RINSTR`/`RUSERBX`, efetivamente liberando aquele valor do cálculo
de crédito usado (`ganlib4.prg:17386-17397`). Cada liberação é registrada em log via
`AddLogMessageMQ("LC", "Retorna_Credito()", "DES", ...)`. Isso mostra que o **bloqueio de crédito**
associado a uma compra pela Lista de Casamento é implementado como um **lançamento negativo sintético
em `TCREC`** identificado por uma string de convenção (`"SITE CL: "+pedido`) dentro do campo de
observação/instrução, e não por um campo estruturado dedicado — uma convenção textual usada como
mecanismo de controle de negócio **[INFERÊNCIA sobre robustez]**: buscas por essa string são
sensíveis a qualquer mudança de formatação do texto gerado na hora da reserva de crédito.

---

## Telas administrativas pequenas

### `ss_gan_tela_cliente_fiscal.prg` — manutenção manual de dados fiscais do cliente

Tela simples que permite a um usuário alterar 3 campos fiscais de um cliente já cadastrado:
- **Inscrição Estadual** (`RINSC`).
- **Contribuinte (S/N)**, que na verdade grava o campo `SCADGER->RME` com a **lógica invertida** de
  `IsContribuinte`: se o operador marca "Contribuinte = S", o código grava `RME := .F.` (não isento);
  se marca "N", grava `RME := .T.` (`ss_gan_tela_cliente_fiscal.prg:37,83`) — reforça que `RME`
  semanticamente representa "isento/não-contribuinte", nunca "é contribuinte" diretamente, apesar do
  nome do campo não deixar isso óbvio.
- **Emite NF-e (S/N)**, que grava o campo textual `SCADGER->SEMIT_NFE` com os literais `"SIM"`/`"NAO"`
  (não booleano) (`ss_gan_tela_cliente_fiscal.prg:38,90-103`).
- Cada uma das três alterações, se realmente mudou o valor, gera uma linha de auditoria na tabela
  `LOG_CLI` (campos `LCOD`, `LCAMPO`, `LDE`, `LPARA`, `LUSER`, `LDATA`, `LHORA`) antes de efetivar a
  gravação (`ss_gan_tela_cliente_fiscal.prg:50-64,70-85,89-105`) — um padrão de auditoria de "valor
  antes/depois por campo" diferente do padrão `SalvaClienteWCS`/`RegAlteracao` visto em
  `CadastraClienteSitexGAN`; **[INFERÊNCIA]**: sugere que existem pelo menos dois mecanismos de
  auditoria de alteração de cadastro de cliente coexistindo no sistema, usados por rotinas diferentes.
- Cada uma das três alterações usa seu próprio `rec_lock()`/`DbUnlock()` **separadamente**, ou seja, a
  operação como um todo não é atômica — é tecnicamente possível (embora improvável na prática) que a
  IE seja alterada com sucesso mas a alteração de contribuinte falhe por "registro em uso"
  (`ss_gan_tela_cliente_fiscal.prg:49,69,89`, cada bloco emite `Alert("registro com lock")`
  independentemente).

### `ss_gan_corcidvend.prg` — correção de endereço quando a cidade do cadastro do cliente/vendedor está incorreta

Ferramenta de correção pontual de dados mestres: a partir de um código de vendedor e um CEP digitados
manualmente, sobrescreve **todos os três blocos de endereço** (principal, cobrança, entrega) do
registro `SCADGER` daquele código, usando os dados do CEP encontrados na base DNE (`SCADDNE`)
(`ss_gan_corcidvend.prg:56-81`). Se existir também um registro correspondente em uma segunda área
`o_scadger` (**[INFERÊNCIA]**: possivelmente uma segunda conexão/alias apontando para outro ambiente ou
para a mesma tabela em contexto de correção em lote — não foi possível confirmar a natureza exata de
`o_scadger` nos arquivos analisados), a mesma correção é replicada também nesse segundo registro
(`ss_gan_corcidvend.prg:86-117`). Esta é uma ferramenta de manutenção, não um fluxo de negócio regular
— existe porque o PAF (módulo fiscal) apresentava erro quando a cidade do endereço do vendedor estava
incorreta (título da tela: `"CORRECAO DO ENDERECO DO VENDEDOR - PAF - ERRO DE SCADCID"`).

---

## Resumo de campos de controle de bloqueio/status em `SCADGER` (consolidado deste levantamento)

| Campo | Quem escreve | Semântica observada |
|---|---|---|
| `RBLOQ` | `bloqueia_cliente.prg`/`desbloqueia_cliente.prg` (manual), `credito.prg` (reavaliação SPC/SERASA e regra de tabela `"73"` para PF), `cad_func_rm.prg` (via interface RM) | Bloqueio "geral" — impede devolução/venda (ver `caixa_lib.prg:8785` citado na Fase 1) |
| `RBLOQM` | `bloqueia_cliente.prg`/`desbloqueia_cliente.prg` | Sempre setado em conjunto com `RBLOQ` nessas duas rotinas — **[INFERÊNCIA]** possivelmente "bloqueio de monitoramento" (nome sugerido na Fase 1: "Bloqueio de monitoramento (Serasa?)"), mas neste levantamento apareceu apenas como acompanhante redundante de `RBLOQ`, nunca com lógica própria distinta |
| `RBLOQ_PG` | `Recal_Credito_Cliente` (automático, por inadimplência), `cad_func_rm.prg` | Bloqueio específico de **pagamento em atraso** (título vencido há mais de 1 dia), recalculado periodicamente, independente de `RBLOQ` |
| `RCREDUS` | `Recal_Credito_Cliente`, `credito.prg` (zerado para cliente "CONSUMIDOR") | Valor de crédito/dívida em uso — soma de títulos vencidos elegíveis + compromissos de compra ainda não faturados |
| `RLIMCRED` | `CadastraClienteSitexGAN` (zera na criação, preserva depois), `credito.prg` (zera para "CONSUMIDOR") | Limite de crédito concedido — nunca é definido automaticamente com valor positivo pelas rotinas analisadas; a atribuição de um limite positivo ocorre fora do escopo deste levantamento (provavelmente tela de análise de crédito não coberta aqui) |
| `RSTATUS` | `gera_cadas.prg` (fornecedor: `L/I/N/V/B`), `bloqueia_cliente.prg` (cliente: `'C'`), `receive_customer_web.prg` (força `'L'` após cadastro via MarketPlace) | **Dois vocabulários de status diferentes convivendo no mesmo campo**, dependendo de qual rotina o gravou — não há um domínio único e documentado de valores válidos |
| `RME` | `CadastraClienteSitexGAN`, `ss_gan_tela_cliente_fiscal.prg`, `gera_cadas.prg` | Semântica invertida: `.T.` = isento/não-contribuinte, `.F.` = contribuinte — usado por `IsContribuinte()` |
| `RNEEDEXPOR` | `gera_cli` (ganlib2.prg) | Flag "0 = precisa exportar para o SAP", setado para `1` após exportação bem-sucedida |
| `RSAP` | `gera_cadas.prg` | `"S"` se `RCOD` começar com `F` ou `T`; senão `"N"` — derivado do prefixo do código, não independente |

---

## Observações finais e pontos de atenção para reimplementação em Java

1. **Não existe uma única "regra de bloqueio de crédito"** — há pelo menos quatro mecanismos
   independentes que podem impedir uma venda/faturamento: (a) bloqueio manual/administrativo (`RBLOQ`
   via `bloqueia_cliente.prg`), (b) bloqueio automático por inadimplência (`RBLOQ_PG` via
   `Recal_Credito_Cliente`), (c) bloqueio por consulta externa SPC/SERASA/TELECHEQUE (reavalia `RBLOQ`
   dentro do próprio `credito.prg`), e (d) bloqueio de operação interestadual para não-contribuintes
   (`BloqFatInterest`, independente de `SCADGER`, calculado no momento do faturamento). Uma
   reimplementação Java precisa decidir explicitamente se estes quatro mecanismos continuam
   independentes ou são unificados — o sistema atual **não** os unifica.
2. **O campo `RSTATUS` tem no mínimo dois vocabulários de valores conflitantes** (`L/I/N/V/B` para
   fluxo de fornecedor via SAP, `C` para bloqueio manual de cliente) sem um enum único documentado —
   qualquer reimplementação deveria decidir se separa esses dois conceitos em campos/enums distintos.
3. **A convenção de prefixo de letra no código do cliente/fornecedor (`RCOD`) é a única fonte da
   verdade sobre o "papel" da pessoa** (cliente/fornecedor/vendedor/funcionário/transportadora) — não
   há um campo de tipo explícito. Uma reimplementação relacional deveria considerar modelar isso como
   um enum/campo de tipo explícito desde o início.
4. **Múltiplas rotinas reimplementam a mesma lógica de geração de próximo código sequencial por letra**
   (`Gera_Cod_Func`, `CodCliLC`, `checa_dados`, a tela `lcasam.prg`) — candidatas fortes a serem
   unificadas em um único serviço de geração de identificador na reimplementação.
5. **Duas vias de persistência para a mesma operação de negócio** (SQL direto + camada RDD/DBF) em
   `bloqueia_cliente.prg` merecem investigação adicional antes de decidir a estratégia de persistência
   Java — pode haver leitores do dado (relatórios, outras rotinas .prg fora do escopo deste documento)
   que dependam de uma via específica.
6. Diversas validações de negócio (endereço, CEP, contribuinte) podem ser **completamente desligadas
   por parâmetro de sistema (régua)** sem alteração de código (`_APPVEND_VLD_ADDRESS`,
   `_ATIVACADCID`, `_ATIVABLOQCLI`, etc.) — a reimplementação precisa decidir se mantém esse grau de
   configurabilidade em runtime ou se fixa as regras em código/configuração de deploy.
