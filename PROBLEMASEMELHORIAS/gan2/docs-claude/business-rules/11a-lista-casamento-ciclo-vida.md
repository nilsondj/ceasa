# Lista de Casamento (LSTCOBS + LSTCASAM) — Ciclo de Vida Completo

> Reconstruído por engenharia reversa do código-fonte xHarbour/Harbour do GAN (ERP Fast Shop S.A.),
> banco Oracle via SQLRDD. Complementa o levantamento de dados em
> [`data-model/12-lista-casamento-e-residuais.md`](../data-model/12-lista-casamento-e-residuais.md)
> (seções `LSTCASAM` linhas 9-114 e `LSTCOBS` linhas 117-194), lido integralmente antes desta análise.
>
> Este é o último dos 12 domínios da Fase 2. Diferente dos módulos anteriores, este domínio tem uma
> particularidade estrutural importante descoberta apenas durante a leitura do código (não estava
> visível na Fase 1): o sistema vive hoje **em duas camadas concorrentes** — o modelo fiscal legado,
> inteiramente baseado em `LSTCASAM`/`LSTCOBS` e nas notas fiscais de venda/remessa/devolução, e uma
> camada mais nova de **Gestão de Créditos (GC)**, um microsserviço externo acessado via fila de
> mensagens (`MQOperacaoGC`), que hoje é a fonte de verdade para saldo, bloqueio e boa parte do
> extrato da lista. A seção 1 explica essa arquitetura antes de entrar no ciclo de vida do item, porque
> ela muda o sentido de quase todas as perguntas-guia do escopo original.
>
> Toda regra de negócio cita `arquivo.prg:linha`. Deduções sem confirmação direta no código estão
> marcadas **[INFERÊNCIA]**. Mensagens de erro/alerta são citadas literalmente entre aspas.

## Metodologia e escopo efetivo

Lidos por inteiro: `lcasam_af.prg` (407 linhas), `extlstcasam.prg` (25 linhas), `reimporta_lc.prg`
(168 linhas) e `reimporta_listas_casamento.prg` (146 linhas, quase idêntico ao anterior — ver §11.3).

Lidos por leitura dirigida (grep de `lstcasam->|lstcobs->` seguido de leitura do corpo das funções
candidatas) nos arquivos grandes: `lcasam.prg` (9.818 linhas — cadastro de cabeçalho/item, AF,
devolução, encerramento, bloqueio, extrato), `monitorlc.prg` (3.348 linhas — monitor Site↔GAN e
utilitários de reprocessamento), `ganlib1.prg`/`ganlib2.prg`/`ganlib3.prg` (funções `lstaf`/`lstaf2`,
`EfetivarAF`, `GravaStatusAF`, `veriflst`/`verifprodlst`), `ss_gan_gc_importa.prg` (3.407 linhas — a
camada de Gestão de Créditos), `ss_gan_remessa_lc.prg` (1.599 linhas — reconciliação de notas
R4/R5, fora da lista original de arquivos indicada mas essencial ao domínio), `caixa.prg`/
`caixa_lib.prg` (grep — ver §4.2) e `gan_1.prg`/`gan_23f.prg`/`trocas.prg` (grep pontual).

**Fora do escopo desta rodada** (identificados mas não lidos em profundidade): `internet.prg`
(geração de AF vinda do site), `weddinglistregistration.prg`, `monitora_reserva.prg`, `rot_dir.prg`,
`gan_2.prg` (fluxo de devolução genérico), e o restante de `gan_23f.prg` além do trecho de `LSTCASAM`
citado no §4.2. Ver §12 para a lista completa de pontos que precisam de leitura adicional.

---

## 1. Arquitetura em duas camadas: o modelo fiscal legado e a Gestão de Créditos (GC)

A Fase 1 documentou `LSTCASAM`/`LSTCOBS` como se fossem a única fonte de verdade do domínio. A leitura
do código mostra que, para a operação corrente (saldo da lista, bloqueio, extrato de convidados,
produtos/serviços resgatados), a fonte de verdade **hoje é um sistema externo de créditos ("GC" —
Gestão de Créditos, projeto RFS35955)**, acessado por toda a tela principal da lista
(`SituacaoGeral()`, `lcasam.prg:7894-8199`) através da função `MQOperacaoGC()`, que envia mensagens
(`"BS"` = balance/saldo, `"RM"` = presentes/convidados, `"GR"` = produtos e serviços resgatados,
`"AC"` = abertura de conta, `"BQ"`/`"DQ"` = bloqueio/desbloqueio) a uma fila (MQ) e aguarda resposta em
loop (`Do While .t. ... lnRetorno := MQErro(...)`, ex. `lcasam.prg:7912-7920`).

- Toda lista, nova ou antiga, ganha uma **conta de crédito** (`LSTCOBS->BCONTAGC`) no momento do
  cadastro, via `MQOperacaoGC( "AC", nCodLst, cCodNoivo, cCodNoiva, .t., sen_nome, @cContaCred )`
  (`lcasam.prg:3880`), cujo retorno é gravado em `LSTCOBS->BCONTAGC` por `GravaDadosLst()`
  (`lcasam.prg:4304`).
- O saldo mostrado ao operador nunca vem de uma soma sobre `LSTCASAM`; vem da resposta
  `hBalance['data']["available"]` da operação `"BS"` (`lcasam.prg:7913-7922`, `8652-8661`).
- Bloqueio/desbloqueio de lista (`LC_BLOQUEIO()`, `lcasam.prg:8640-8721`) é uma operação remota
  (`"BQ"`/`"DQ"`) — o campo local `LSTCOBS->BBLOQ` (campo **não documentado na Fase 1**) e
  `BSITUACAO` (alternando entre `1`=Ativa e `5`=Bloqueada, `lcasam.prg:8712`) são apenas espelhos
  locais gravados **depois** que a operação remota confirma sucesso.
- O extrato de "produtos e serviços resgatados"/"convidados" (abas da tela principal) também vem do
  GC (`MQOperacaoGC("RM"...)`, `MQOperacaoGC("GR"...)`, `lcasam.prg:8016, 8069`), não de uma consulta
  a `LSTCASAM` — exceto na aba "Não comprados" do modelo antigo (`BNOVALC=0`), que ainda usa
  `LSTCASAM`/`FTABPR` local (`lcasam.prg:7976-8010`).

Há uma rotina inteira dedicada a **migrar o histórico de `LSTCASAM`/`FRSAID`/`FRSCOMP` para dentro do
GC** (`ss_gan_gc_importa.prg`, função `Importa_lista()`, `ss_gan_gc_importa.prg:281-853`): ela lê o
extrato calculado localmente (`LC_Monta_Extrato()`, `ss_gan_gc_importa.prg:854`) e envia uma série de
mensagens `ADD_CREDIT`/`USE_CREDIT`/`CANCEL_ADD_CREDIT`/`CANCEL_USE_CREDIT` ao GC, uma por operação
histórica (códigos internos `CA`=venda, `CC`=uso de crédito/resgate, `CS`=cancelamento,
`LM`/`AM`=lançamento/ajuste manual, `DC`=devolução em migração — `ss_gan_gc_importa.prg:309-781`).
Cada lista migrada é marcada com `LSTCOBS->BCUTOVER='*'` (`ss_gan_gc_importa.prg:236,251`) para não
ser reprocessada. Os jobs `reimporta_lc.prg`/`reimporta_listas_casamento.prg` rodam esse mesmo
`Importa_lista()` diariamente (via `#include "ss_gan_gc_importa.prg"`) para listas com movimento do
dia anterior (`bsituacao=1 AND (bbloq IS NULL OR bbloq<>1)`, `reimporta_lc.prg:42-46`) — ver §11.3
para a diferença entre as duas versões desse job.

**Conclusão prática para a reescrita em Java**: o "coração" fiscal descrito na Fase 1
(`NNF`/`NNFR4`/`NNFREM`/`NNFD4`/`NNFD5`/`NNFDV`) ainda existe e ainda é usado para *emitir* as notas
fiscais reais (a mercadoria continua saindo fisicamente pelo módulo fiscal padrão do GAN), mas o
**saldo/crédito do casal — a pergunta de negócio "quanto ainda pode ser gasto nesta lista" — não é mais
respondida localmente**; é delegada ao GC. Qualquer reescrita precisa decidir se replica o GC como
serviço externo ou o internaliza.

---

## 2. Criação da lista (cabeçalho `LSTCOBS`) — `CadNovaLst()`, `lcasam.prg:3424-3929`

Fluxo operado por vendedor/atendente, chamado a partir do menu principal de `MAIN()`.

### 2.1 Validações do casal
- CPF do(a) noivo(a) validado por `cpfcgc()` e obrigatório (`lcasam.prg:3665-3666, 3746-3747`).
- **CPF do noivo não pode ser igual ao da noiva**: `"Cpf do Noivo igual ao da Noiva !!"`
  (`lcasam.prg:3762`).
- **Uma lista aberta por CPF**: `PermiteCadNoivosLC(cCPF)` bloqueia novo cadastro se o CPF já tem lista
  em aberto, com a mensagem `"CPF " + CPF + " ja' possui lista em aberto!"`
  (`lcasam.prg:3719-3733, 3812-3830`) — a validação roda **duas vezes**, uma para a noiva e outra para
  o noivo, e pode reprovar por qualquer um dos dois CPFs.
- Se o CPF não existe em `SCADGER`, um cadastro de cliente é criado na hora
  (`CadastroClienteGan()`, `lcasam.prg:3682-3690, 3775-3783`) — a Lista de Casamento pode ser o
  primeiro cadastro de um cliente novo no GAN.

### 2.2 Data do casamento e encerramento
- **Data do casamento deve ser estritamente futura** e **não pode exceder N dias a partir de hoje**,
  onde N vem da régua `_DIAS_CADLC` (`nDiasLimite := Val(regua("_DIAS_CADLC"))`, `lcasam.prg:3483`):
  `Valid !Empty(dDtCasam) .and. dDtcasam > Date() .and. dDtcasam <= Date()+nDiasLimite`
  (`lcasam.prg:3847`). O comentário do código mostra que esse limite já foi um valor fixo de 120 dias
  antes de virar parâmetro configurável (`// Valid ... dDtcasam <= Date()+120`, `lcasam.prg:3846`).
- **Data de encerramento é sempre `data do casamento + 10 dias`**, calculada automaticamente e travada
  contra edição livre: `Get dDtEncer When ... Valid ... dDtEncer >= dDtCasam+10`
  (`lcasam.prg:3852-3853`), e gravada como tal em `GravaDadosLst()`:
  `lstcobs->bDtencerra := dDtCasam+10` (`lcasam.prg:4288`).

### 2.3 Endereço de entrega
CEP validado contra uma restrição de roteirização/frota (`ValCepRestricao(cCEPEntr,nNumEntr)`,
`lcasam.prg:3567`) antes de aceitar o endereço — se reprovado, o operador escolhe entre digitar outro
CEP ou abandonar o cadastro.

### 2.4 Itens iniciais — "lista padrão" (template)
Antes de confirmar, o vendedor escolhe opcionalmente uma **lista padrão** pré-cadastrada
(`LSTPAD_CB`/`LSTPAD_IT`, tela `TabLista()`→`ItensListaCasam()`, `lcasam.prg:4594-4794`) cujos itens
são copiados para `LSTCASAM` em `GravaDadosLst()` se `nCadLista<>0`
(`lcasam.prg:4312-4343`), com `NUSER := "LST PADRAO"` (`lcasam.prg:4326`) e `NCF := "0"` (mensagem de
cartão padrão, `lcasam.prg:4332`). Cada item recebe `NSEQGERAL := PegaId("CODLCSEQ")`
(`lcasam.prg:4316,4329`) e dispara `GeraXML(2, nCodLst, nCodSeqGeral, ...)` para replicar o item ao
site (`lcasam.prg:4341`). **Não há limite de quantidade de itens** encontrado no código de cadastro —
nem por lista padrão, nem no cadastro manual posterior (`ManLstCas()`, `lcasam.prg:9001-9027`) — o
único controle observado é de produto elegível: apenas produtos existentes em `ECADMAT`/`FTABPR`
entram na tela de "produtos disponíveis" (`lcasam.prg:7985`).

### 2.5 Cabeçalho — `GravaDadosLst()`, `lcasam.prg:4228-4356`
`BSITUACAO := 1` (Ativa) no cadastro (`lcasam.prg:4267`). Vários campos são gravados vazios com o
comentário explícito `//// falta definir` no próprio código-fonte —
`BOBS1`/`BOBS2`/`BOBS3`, `BDTE1`/`BDTE2`/`BDTE3`, `BBRINDE`, `BSENHA`, `BMSGCONV`
(`lcasam.prg:4278-4287`) — confirmando a observação já registrada na Fase 1 de que esses campos
existem na tabela mas nunca tiveram regra implementada. Ao final, `GeraXML(1, nCodLst, ..., @cResp)`
envia o cabeçalho ao webservice do site (`lcasam.prg:4311`).

### 2.6 Adição/remoção de itens após o cadastro — `ManLstCas()`
Itens podem ser inseridos (`Ins`) ou removidos (`Del`) a qualquer momento depois do cadastro inicial,
em lote, confirmados de uma vez (`"CONFIRMA A EXECUCAO DAS ACOES NESTA LISTA ?"`,
`lcasam.prg:8974`). A remoção é um **DELETE físico** de `LSTCASAM`
(`"DELETE FROM LSTCASAM WHERE SR_RECNO=?"`, `lcasam.prg:8988`) — não há soft-delete — precedido de
notificação ao site via `GeraXML(5, ...)` (`lcasam.prg:8987`). Existe ainda um mecanismo alternativo de
inclusão em massa por **leitura de coletor de código de barras** (EAN via `ECADBAR`), que insere um
registro de `LSTCASAM` por unidade de produto escaneado (`lcasam.prg:6894-6919`) — aparenta ser um
recurso legado para cadastro físico em loja via coletor.

---

## 3. `NTAB = "LC"` não é um placeholder — é o código de tabela definitivo do item

A Fase 1 registrou como não confirmada a hipótese de que `NTAB` mudaria de `"LC"` para o código real da
tabela de venda quando o item fosse comprado. A leitura do código **refuta essa hipótese**: `NTAB`
permanece `"LC"` durante todo o ciclo de vida do item. É esse valor fixo que identifica, em `FCARPED`/
`FCPED_AT`/`FCPED_CP`, que aquele pedido/linha pertence a uma Lista de Casamento — o sistema busca
sistematicaticamente por `"1"+filial+pedido+"LC"` tanto antes quanto depois da venda
(ex.: `fcped_at->( DbSeek("1"+lstcasam->nfilnfvf+str(lstcasam->nped,7)+lstcasam->ntab) )`,
`lcasam.prg:1691`, onde `lstcasam->ntab` já vale `"LC"`; e, de forma ainda mais direta, o valor é
**hardcoded** como literal `"LC"` em vários pontos que já assumem o item comprado, ex.
`fcped_cp->( DbSeek(Str(nfir,1)+lstcasam->nfil+str(lstcasam->nped,7)+"LC"))` em
`ss_gan_remessa_lc.prg:401,458`). O campo que de fato indica se o item já foi comprado é `NPED`
(pedido de venda vinculado) e `NNF` (nota fiscal emitida), não `NTAB`. Um segundo campo,
`NCODTABOR`, é que recebe o código real da tabela de venda de origem — mas como cópia informativa de
`FRSAID->STABORIG` (`monitorlc.prg:1979,2019,2269`), não como substituto de `NTAB`.

---

## 4. Da inclusão na lista até a venda — vínculo com `FCARPED`/`FRSAID`

### 4.1 Quem paga (presenteador) vs. quem recebe (noivos)
`NNOIVO`/`NNOIVA` identificam sempre o casal dono da lista (idênticos em todos os itens). `NPRES`
identifica **quem efetivamente pagou o presente** (o convidado/presenteador), e é alimentado a partir
de `FCARPED->CPRES`/`FCPED_AT->CPRES` no momento em que o item é vinculado ao pedido de venda
(`monitorlc.prg:1965-1968, 2004-2009, 2166-2172, 2254-2259`) — ou seja, **`NPRES` só existe depois que
alguém compra o item**; antes disso o campo fica vazio. Isso confirma a leitura de negócio: qualquer
convidado pode ser o "presenteador" de um item específico dentro da lista de um casal.

### 4.2 O vínculo real acontece fora do PDV — refatoração "Golden Friday" (`CH0134311`)
O comentário `CH0134311 (Golden Friday Murozaki)`, citado várias vezes em `lcasam.prg` e presente na
Fase 1 apenas como observação de rodapé, marca uma refatoração que **removeu a consulta linha-a-linha
de `LSTCASAM` do PDV**. Em `caixa.prg`, dezenas de blocos que antes abriam e percorriam `LSTCASAM` no
momento da venda estão hoje comentados com o prefixo `// WDB GOLDENFRIDAY`
(ex. `caixa.prg:1676-1697, 2265, 11086-11095, 11186-11195`), substituídos por uma consulta muito mais
simples que usa um campo **`FCARPED->CLST`** (código da lista gravado diretamente no pedido) e
valida apenas se o comprador é um dos noivos ou um convidado (`caixa.prg:2688-2691, 3506-3548,
10788-10891, 14045-14048`):
```
lConvidadoLC := lstcobs->(dbSetOrder(3), Dbseek(str(val(FCARPED->CLST),6))
                 .AND. FCARPED->CCODCLI != LSTCOBS->BNOIVO .AND. FCARPED->CCODCLI != LSTCOBS->BNOIVA)
```
*(`caixa.prg:14048`)* — ou seja, hoje o vínculo item-a-item da venda com `LSTCASAM` **não** acontece
no PDV; ele é reconstruído depois, por rotinas de reconciliação em lote (§6) ou passa a não ser mais
necessário porque o crédito da venda já foi debitado da conta GC no próprio fechamento do PDV (chamadas
`MQOperacaoGC("USE_CREDIT"...)`/`ADD_CREDIT` observadas em `caixa.prg:6697-6729`, fora do escopo desta
leitura aprofundada).

### 4.3 `monitorlc.prg` como recuperador de notas, não como sincronizador em tempo real
O `Main()` de `monitorlc.prg` (`monitorlc.prg:50-227`) é um menu operado manualmente (opções
"Processamento das Listas Pendentes SITE↔GAN", "Exportação de Créditos", "Monitoração de Transações
do Gestor de Crédito") — não roda um laço contínuo automático de sincronização item-a-item. As únicas
rotinas que efetivamente escrevem `LSTCASAM->NNF` a partir de `FRSAID`/`FRSCOMP`
(`ReprocessaNF()`, `monitorlc.prg:1889-2048`, e `ReprocAllNF()`, `monitorlc.prg:2054-2333`) são
**ferramentas de reprocessamento manual restritas por usuário**:
`If AllTrim(Upper(sen_nome)) $ "CLAUDIOM_INTERFAC"` (`monitorlc.prg:189, 194`) — ou seja, o vínculo
"nota de venda → item da lista" tem uma via de reparo manual, operável apenas por dois usuários
nomeados no código, e não por um job automático de rotina.

---

## 5. Autorização de Faturamento/Entrega (AF)

### 5.1 Gatilho e validação — `lstPodeAFDEV()`, `lcasam.prg:1646-1727`
Função central chamada antes de qualquer emissão de AF ou devolução (parâmetro `cTipo`: vazio/outro
= AF, `"D"` = devolução). Regras:
- Item **sem** `NAF` e **sem** `NNFREM` → livre para gerar AF.
- Item que já tem `NNFREM` (já retirado) → bloqueia: **"Este item ja foi retirado e nao tem porque
  emitir uma AF"** (`lcasam.prg:1659`).
- Item com AF já emitida e **já confirmada** (`NFAZ_RB=.T.`) → avisa a data já autorizada e pergunta se
  quer **cancelar a AF anterior e gerar outra**: **"Este item ja' possui a AF NNNNNN e ja esta
  autorizada a entrega para DD/MM/AA... Se voce continuar a Autorizacao de Faturamento anterior sera
  cancelada... Continuar assim mesmo ?"** (`lcasam.prg:1666-1669`) — ou seja, **não há trava real**
  contra reemissão; é apenas uma confirmação, e a AF anterior é sobrescrita.
- Para devolução (`cTipo="D"`): bloqueia se a filial da NF de venda está na régua
  `_FILIALDESATIVADA` (**"Esta filial ... esta desativada, utilize o modulo CHECKLIST..."**,
  `lcasam.prg:1682-1684`), e bloqueia se a entrega já foi autorizada ao cliente — nesse caso a
  devolução deixa de ser possível pela tela de Lista de Casamento e precisa passar pelo módulo de
  Trocas: **"Utilize o modulo de Trocas para fazer o Check List."** ou **"Este produto foi autorizado a
  ser entregue pelos noivo e nao pode mais ser devolvido."** (`lcasam.prg:1695, 1697`).
- Ainda para devolução, valida que a NF de venda está aprovada pela SEFAZ (ou emitida em contingência)
  antes de liberar: **"NF nao aprovada pelo SEFAZ e nem emitida em Contingencia."**
  (`lcasam.prg:1716-1718`).

### 5.2 Efetivação — `EfetivarAF()`, `ganlib3.prg:547-1078`
Função pesada, chamada tanto pelo GAN (`cOrigem="G"`) quanto pelo site (`cOrigem="S"`/`"E"`).
- Se `cOrigem="E"` (cancelamento pelos próprios noivos, via site): cancela a AF vigente
  (`GravaStatusAF("11", nNumAf)` — comentário no código: *"AF Cancelada pelos noivos no SITE"*),
  zera `NAF`/`NFAZ_RB`, e remove eventual registro de agenda de entrega/instalação
  (`ganlib3.prg:599-611`).
- Antes de confirmar a AF, valida disponibilidade de **Entrega/Instala** (serviço agendado) e
  disponibilidade de **pack** (embalagem física do produto). Cada motivo de reprovação grava um código
  de status diferente via `GravaStatusAF()`: `"5"` = *"Af Cancelada por indisponibilidade de
  entrega/instala"* (`ganlib3.prg:755`), `"6"` = *"Af Cancelada por falta de pack"* (múltiplas
  ocorrências, ex. `ganlib3.prg:834, 850, 858, 893, 909, 917, 981, 998, 1007`).
- Produto fora de linha sem pack disponível bloqueia definitivamente com mensagem específica:
  **"Pedido com produto XXXXXXXXXXXXXX sem pack e fora de linha^Nao e' permitida a autorizacao da
  entrega"** (`ganlib3.prg:1032`).
- Se tudo passa, grava a AF de fato: `NAF`, **`NAVULSO := .t.` sempre** (mesmo quando a autorização não
  é logicamente "avulsa" no sentido de fora do fluxo de encerramento — é o único caminho de código que
  seta este campo), `NAUTORIZ` (usuário ou nome vindo do site), `NDTE` (data de entrega), `NORIGEM`
  (`"G"` ou o valor vindo do site) e **`NFAZ_RB := .t.`** — a flag que efetivamente libera o item para
  o fluxo de separação/expedição (romaneio de bipagem) — `ganlib3.prg:1051-1059`.

### 5.3 `GravaStatusAF()`, `ganlib3.prg:1115-1165`
Toda mudança relevante de status de AF (confirmada, cancelada, cancelada por falta de pack, etc.) gera
uma linha na fila `LSTSTATUS` (`enviado := " "` — pendente de envio ao site), consumida depois por
integração externa. Este é o único log estruturado do fluxo de AF; não há equivalente ao `EATEC_LOG`
do módulo de Assistência Técnica (comparar com `docs-claude/business-rules/10a-...md` §1) — a auditoria
de AF é uma fila de eventos para o site, não um histórico de estados para consulta interna.

### 5.4 Impressão/exportação — `lstaf()`/`lstaf2()`, `ganlib1.prg:67147-67375`
`lstaf()` gera um XML da AF para o site (destino `/home2/intranet/lstcasam/`), incluindo se o envio é
por e-mail (`lstcobs->bfax_email == "E"` e e-mail cadastrado) ou impressão física
(`ganlib1.prg:67151-67176`). `lstaf2()` imprime o documento físico "Autorização de Faturamento" com
assinatura dos noivos — usado tanto no fluxo normal quanto na reimpressão (`reimpaf()`,
`lcasam.prg:1949-2048`).

### 5.5 A regra dos "10 dias após o casamento" — três implementações distintas
A regra aparece em **três pontos diferentes do código, com efeitos diferentes**, o que é uma fonte
provável de confusão de negócio:

1. **`lcasam_af.prg:78-136`** (job batch, `GravaJob("lcasam_af")` ao final, `lcasam_af.prg:402`):
   varre `LSTCOBS` com `BDTC+10 <= hoje` e `BSITUACAO=2`, mas **só para listas do estado de SP**
   (`scadcid->duf=="SP"`, `lcasam_af.prg:86`) — envia e-mail de aviso de encerramento ao time
   responsável pela filial (`ger_mail`) e avança `BSITUACAO` de `2` para `3` (**não** encerra a lista;
   apenas sinaliza que passou dos 10 dias e precisa de ação humana).
2. **`encerralst()`, `lcasam.prg:1849-1947`** (procedimento interativo, ver §8 abaixo): compara
   `date() <= bdtc+10` para **bloquear** o encerramento manual antes do prazo — **"Lista somente
   podera ser encerrada apos 10 dias da data de casamento!"** (`lcasam.prg:1891`).
3. **`CadNovaLst()`/`GravaDadosLst()`**: grava `BDTENCERRA := BDTC+10` no cadastro (§2.2) — um valor
   fixo, não recalculado depois.

---

## 6. O ciclo fiscal R4/D4/R5/D5 — reconciliação em lote, não em tempo real

A Fase 1 descreveu esse ciclo (nota de venda → nota "R4" de transferência entre filiais → nota "R5"/
remessa final → eventuais notas de devolução "D4"/"D5"/"DV") como a "peculiaridade forte" do domínio, a
partir do nome e uso pontual dos campos. A leitura das funções que efetivamente escrevem esses campos
mostra que:

### 6.1 A implementação mais completa (`veriflst()`/`verifprodlst()`) é código não referenciado
`ganlib2.prg:2685-3161` contém a lógica mais completa e correta de reconciliação: para cada item,
localiza a NF de venda (`VF`/`VM`/`N1`/`MF`), verifica se foi cancelada e religa `NNF`/`NDTNF`/
`NSERIE`; localiza a nota `"R4"` de transferência a partir de `FCPED_AT`→`FCPED_CP`→`FRSAID` e grava
`NNFR4`/`NDTR4`/`NSERIE_R4`; localiza a devolução relativa à R4 (nota `"D4"`) em `ERENT`, grava
`NNFD4`; localiza a nota `"R5"` (remessa final, tipos `R5`/`N3`) e grava `NNFREM`/`NDTREM`/
`NSERIE_REM`; localiza a devolução relativa à R5 (`"D5"`/`"N4"`, ou `"DV"` quando a nota original é
`"VM"`) e grava `NNFD5`. **Busca exaustiva confirma que nem `veriflst()` nem `verifprodlst()` são
chamadas em nenhum outro ponto do código-fonte pesquisado** (grep de `veriflst(` e `verifprodlst(` em
todo o repositório retorna apenas as próprias definições). **[Achado — código não referenciado,
candidato a dead code; ver §12.]**

### 6.2 O mecanismo que de fato roda em produção: `ss_gan_remessa_lc.prg`
Um arquivo separado (1.599 linhas), **fora da lista de arquivos indicada no escopo original desta
tarefa**, reimplementa uma versão equivalente (porém mais restrita) da mesma lógica de R4/R5:
- Seleciona itens com `NNF>0 AND NCANC=.F. AND NFAZ_RB=.T. AND (NNFREM=0 OR NULL) AND (NNFDV=0 OR
  NULL)` (`ss_gan_remessa_lc.prg:328-331`) — ou seja, **só processa itens cuja entrega já foi
  autorizada** (`NFAZ_RB`), diferente da versão em `ganlib2.prg` que processava qualquer item com
  pedido vinculado.
- Para AF avulsa (`NAVULSO`), calcula a data de emissão da nota retroativamente a partir da data de
  entrega e do prazo de antecedência cadastrado por cidade (`ECIDENT`/`EREGENT`,
  `ss_gan_remessa_lc.prg:353-370`).
- Localiza e grava `NNFR4`/`NNFREM` (`ss_gan_remessa_lc.prg:374-488`) via `UPDATE LSTCASAM ... WHERE
  SR_RECNO=?` dentro de uma única `BeginTransaction`/transação para todos os itens processados
  (`ss_gan_remessa_lc.prg:339,601-653,659`).
- Um bloco quase idêntico (mesmos comentários, mesma lógica linha a linha) existe também dentro de
  `gan_1.prg`, dentro do procedimento `est7_1p` (`gan_1.prg:35942-36450`) — sugerindo que
  `ss_gan_remessa_lc.prg` é uma extração/cópia posterior desse mesmo bloco de relatório para um
  programa dedicado, ou vice-versa. **Nenhuma chamada a `ss_gan_remessa_lc()` nem a `est7_1p()` foi
  encontrada em outro ponto do código-fonte pesquisado**, nem em `compall.sh` (que compila
  `lcasam_af.gc` como executável autônomo, mas não referencia estes dois). **[INFERÊNCIA — como o
  sistema usa despacho de menu por nome de função em alguns pontos, não é possível descartar com 100%
  de certeza que sejam chamados dinamicamente por um menu não capturado por grep estático; ver §12.]**

### 6.2.1 Uma trava especial: `lst_encerra.prg`
Um terceiro arquivo, também fora do escopo original, contém uma regra que **zera `NNFREM`** quando ele
é igual a `NNF` (`lstcasam->nnfrem == lstcasam->nnf`, `lst_encerra.prg:108-130`) — ou seja, existe uma
proteção explícita contra o caso em que a nota de remessa final coincide com a própria nota de venda
(entrega direta, sem transferência de filial), tratando esse caso como "sem remessa" para efeito de
algum cálculo posterior (o texto ao redor do bloco não foi lido em profundidade — ver §12).

### 6.3 Fechamento do ciclo — `lcasam_af.prg` (job batch diário, confirmadamente ativo)
Diferente das rotinas acima, `lcasam_af.prg` **é** um job real, registrado via `GravaJob("lcasam_af")`
ao final (`lcasam_af.prg:402`) e compilado como executável (`hbmake lcasam_af.gc`,
`compall.sh:662`). Ele varre `LSTCASAM` em três passadas e fecha o ciclo do lado da **devolução**:
1. Itens com `NNF>0 AND NNFDV=0`: procura a NF de venda em `FRSAID`, e se ela tem `SNFENTR`
   (devolução total via `ERENT`, tipos `DV`/`DF`/`MD`/`R2`) ou devoluções parciais via `FRSDV`
   (ou a versão Oracle equivalente, ramo condicional por `IsTableOracle("frsdv")`), grava
   `NNFDV`/`NDTNFDV`/`NSERIE_DF` (`lcasam_af.prg:159-235`).
2. Itens com `NNFR4>0 AND NNFD4=0`: mesma lógica para a devolução da nota R4 (`lcasam_af.prg:253-315`).
3. Itens com `NNFREM>0 AND NNFD5=0`: mesma lógica para a devolução da nota de remessa final
   (`lcasam_af.prg:317-398`), incluindo o campo adicional `NFILD5 := RE_FilLstCasam5(NFIL)`
   (filial de devolução, calculada por regra própria não lida em profundidade).

Cada atualização é logada em arquivo texto (`log/lcasam`), não em uma tabela — não há histórico
consultável de quando cada devolução foi religada ao item, apenas o snapshot final nos próprios campos
de `LSTCASAM`.

---

## 7. Devolução de item — o que acontece com o crédito do presenteador

### 7.1 Caminho na tela de Lista de Casamento — bloqueado após autorização de entrega
Como visto em §5.1, uma vez que a entrega foi autorizada ao cliente (`NAF`/`NFAZ_RB` preenchidos), a
tela de Lista de Casamento **não permite mais devolver o item por ali** — o operador é direcionado ao
módulo de Trocas (**"Utilize o modulo de Trocas para fazer o Check List."**,
`lcasam.prg:1695`). Isso significa que a devolução "normal" de um presente já entregue segue o fluxo
genérico de trocas/devoluções do GAN (`trocas.prg`), que reconhece itens de Lista de Casamento pelas
mesmas chaves `NNFR4`/`NNFREM`/`NSERIE_R4`/`NSERIE_REM` (`trocas.prg:9036-9094, 16461-16464`) — mas o
detalhe desse módulo está fora do escopo desta análise (ver Fase 1, outros domínios).

### 7.2 `F_CriaPedidoDev()` — mecanismo antigo, explicitamente morto
`lcasam.prg:7383-7806` contém uma função dedicada (`F_CriaPedidoDev`) que criava um **novo pedido de
venda** (`FCARPED`) a partir de uma nota de devolução, com condição de pagamento `"CL"` (crédito) e
`CCODCLI := cNoiva` — ou seja, o modelo antigo tratava a devolução como *"a noiva compra de volta com
o crédito gerado pela devolução"*, um pedido novo e completo (copiando itens de `ERECOMP` para
`FCARP_CP`, tratando pack, checklist de entrega/instalação, etc.). **O próprio código-fonte confirma
que esta função está morta**, em comentário deixado por uma varredura de migração Oracle:
> `// RFS36907 SP23 - Esta funcao eh estatica e nao eh chamada em nenhum lugar no prg, portanto a
> migracao da ERENT/ERECOMP neste ponto foi descartada - FabioADL 09/11/2020`
> (`lcasam.prg:7408-7409, 7535-7536`)

Ou seja, um desenvolvedor posterior já verificou e documentou, dentro do próprio código, que
`F_CriaPedidoDev()` não tem chamador — o que é consistente com a busca de referências desta análise
(nenhuma ocorrência de `F_CriaPedidoDev(` fora da própria definição). **[Achado confirmado, não apenas
inferência — ver §12.]**

### 7.3 O que resta como mecanismo vivo de "crédito ao presenteador"
Com `F_CriaPedidoDev()` morta e o modelo de crédito centralizado no GC (§1), a resposta à pergunta
"o que acontece com o crédito do presenteador quando um presente é devolvido" é, hoje:
1. A devolução em si é uma **NF de devolução comum** emitida pelo módulo de Trocas — mecanismo fora
   deste escopo.
2. O crédito resultante não retorna ao presenteador individual (cujo nome/CPF nem é reconsultado neste
   fluxo) — ele é somado à **conta de crédito da própria lista** (`BCONTAGC`) via `MQOperacaoGC`,
   confirmado pelas operações `CA`/`CC`/`CS` de `ss_gan_gc_importa.prg` (§1) e pelo próprio texto de
   ajuda da tela principal: **"Emitir Devolucao- ... gerar credito para que assim possam trocar por
   outros produtos."** (`lcasam.prg:1770-1772`) — o crédito fica disponível para o **casal** trocar por
   outro produto da lista, não é estornado ao cartão/conta do convidado que pagou.
3. Existe uma opção de UI distinta, **"Devolver e manter p/venda"**, para o caso em que o produto
   devolvido "precisa continuar disponível para a venda" (`lcasam.prg:1774-1778`) — sugerindo que a
   devolução padrão retira o item do catálogo de "disponíveis" da lista, e esta opção é uma exceção
   explícita a essa regra. O código exato por trás dessa distinção (dentro de `acLstRemDev`, além do
   texto de ajuda) não foi aprofundado nesta rodada.

---

## 8. Encerramento da lista (`BSITUACAO`) — máquina de estados e um encerramento "fantasma"

### 8.1 Valores confirmados de `BSITUACAO`
| Valor | Significado | Fonte |
|---|---|---|
| 1 | Ativa (default no cadastro) | `lcasam.prg:4267` |
| 2 | Intermediária — aguardando job dos "10 dias" | `lcasam_af.prg:78,87` |
| 3 | Aviso de encerramento enviado (passou dos 10 dias, e-mail disparado) | `lcasam_af.prg:130` |
| 4 | Encerrada | `lcasam.prg:1886,1937` |
| 5 | Bloqueada (via `LC_BLOQUEIO`) | `lcasam.prg:8712` — **não documentado na Fase 1** |

O valor `5` tem **duplo uso confirmado no código**: `reimpaf()` o trata como *"Desativada"*
(`lcasam.prg:1978-1979`, mensagem **"Lista de Casamento NNNNNN Desativada"**) enquanto
`LC_BLOQUEIO()` o usa como *"Bloqueada"* alternando com `1`=Ativa (`lcasam.prg:8712`) — os dois
sentidos (desativação permanente vs. bloqueio temporário reversível) parecem ter convergido para o
mesmo código de situação. **[Achado — nome de estado ambíguo, ver §12.]**

### 8.2 `encerralst()` — a rotina de encerramento manual está morta E contém um bug de SQL
`lcasam.prg:1849-1947` é a única rotina encontrada que avança `BSITUACAO` para `4` de forma manual e
completa (tela "Encerramento de Listas", acesso restrito a gerentes/subgerentes:
**"Acesso permitido apenas para gerentes e subgerentes!"**, `lcasam.prg:1854`). **Busca no
código-fonte inteiro não encontrou nenhuma chamada a `encerralst()`** fora da própria definição —
função órfã, não ligada a nenhum menu localizável estaticamente.

Além de não ter chamador confirmado, a função contém uma query com dois defeitos simultâneos
(`lcasam.prg:1912-1916`):
```
cSql := "UPDATE LSTCASAM SET NGER_AF=?, NnUMaf=?, NDTAF=?, NDTAF=?"+;
        " WHERE  NNOIVO=? and NNOIVA=? and NDTC=? AND "+;
        " NNF > ? AND NNFDV=? AND NTROCA=? AND NAVULSO=? AND (NGER_AF=? OR NFAZ_RB=?"
aData := { .T., nNumAF, Date(), cNoivo, cNoiva, ndtc, 0, 0, .F., .F., .F., .F.  }
Query( cSql, aData, .T., , , 2 )
```
- O `SET` grava a coluna **`NnUMaf`** (`NNUMAF`), não `NAF` — o campo real de AF do item, confirmado
  pela Fase 1 e por todo o resto do código-fonte, é `NAF`; `NNUMAF` **não aparece em nenhum outro
  ponto do código-fonte pesquisado**, nem como campo lido depois. Se a coluna existir fisicamente na
  tabela Oracle (não confirmável sem acesso ao DDL), o encerramento estaria gravando o número da AF em
  um campo morto, nunca lido de volta — o item nunca ficaria de fato marcado como "AF gerada" por este
  caminho.
- O `SET` repete `NDTAF=?` duas vezes, mas a lista de parâmetros (`aData`, 12 elementos) só cobre 12
  das **13** interrogações da string (4 no `SET` + 9 no `WHERE`) — uma incompatibilidade de contagem
  de parâmetros.
- A cláusula `(NGER_AF=? OR NFAZ_RB=?` está **sem o parêntese de fechamento**.

Qualquer um desses dois últimos problemas normalmente causaria erro de sintaxe/bind na execução real
contra o Oracle. **[Achado — bug confirmado por leitura direta do literal SQL, não inferência; como a
função também não tem chamador localizado, o bug pode nunca ter sido exercitado em produção — ver
§12 para a necessidade de validação humana.]**

### 8.3 Portanto: qual é o encerramento real?
Com `encerralst()` órfã, o texto de ajuda da tela principal (`acLstRemDev`, §5.1) indica que o
encerramento de fato acontece através da opção **"Imprime AF Total"**, descrita como: **"Esta opcao
serve para gerar uma AF para todos os produtos que nao possui nenhuma AF emitida. Este caso e' usado
geralmente para encerramento de Lista de Casamento."** (`lcasam.prg:1780-1784`) — ou seja, o
"encerramento" operacional de uma lista, na prática atual, parece ser **a emissão de uma AF em massa
pela tela de item (`acLstRemDev`/`SituacaoGeral`) para todos os itens pendentes**, e não uma transição
formal de `BSITUACAO` para `4` por uma rotina dedicada. O código exato por trás da opção "Imprime AF
Total" dentro de `acLstRemDev` não foi lido em profundidade nesta rodada (a função lida cobre a
navegação e o texto de ajuda, não o `Case` de execução de cada opção — ver §12).

---

## 9. Bloqueio/Desbloqueio de lista — `LC_BLOQUEIO()`, `lcasam.prg:8640-8721`

Operação administrativa distinta de encerramento: registra motivo obrigatório (**"Motivo :"**,
`Valid !Empty(lcMotivo)`, `lcasam.prg:8693`), grava log em tabela dedicada `LSTLOG`
(`INSERT INTO LSTLOG (CODLST,OPERACAO,DATA,LOGIN,MOTIVO) VALUES (?,?,?,?,?)`,
`lcasam.prg:8647,8715`), executa a operação remota no GC (`"BQ"`/`"DQ"`, §1) e só então espelha
localmente `BBLOQ` e alterna `BSITUACAO` entre `1` e `5` (`lcasam.prg:8710-8713`). Não há um "motivo"
fixo pré-definido — texto livre.

---

## 10. "Nova Lista de Casamento" (`BNOVALC`, RFS36241)

Onde o código deixa claro (não foi lido em profundidade o serviço `MQ_NovaLista` em si, apenas seus
pontos de chamada em `lcasam.prg`):
- `BNOVALC = 0` (modelo antigo): a lista de produtos disponíveis para compra vem de uma consulta local
  a `LSTCASAM` (`lcSqlDisponivel`, `lcasam.prg:7899,7976`), e o extrato de convidados/resgates vem do
  GC como no modelo novo.
- `BNOVALC > 0` (modelo novo): **até a lista de produtos disponíveis passa a vir do GC**, via
  `MQ_NovaLista("GL", BCODLST)` (`lcasam.prg:7927`) — no modelo novo, `LSTCASAM` deixa de ser
  consultado mesmo para a aba "Não comprados". Dados de cabeçalho como nome do cônjuge e data do
  casamento também deixam de vir de `LSTCOBS`/`SCADGER` e passam a vir de `MQ_NovaLista("GD", ...)`
  (`lcasam.prg:8148-8159, 8675-8686`), com tratamento de erro via `TRY/CATCH` e log
  (`LogTXT(...,"lcasam")`, `lcasam.prg:8156-8158`) caso a chamada falhe.
- O próprio bloqueio de lista (§9) já consulta `MQ_NovaLista("GD",...)` para o modelo novo e trata o
  caso de lista já desativada no serviço externo: **"Lista desativada no Gestao LC.^Entre em contato
  com o suporte"** (`lcasam.prg:8677-8679`).

Em suma, `BNOVALC` não é apenas uma variação de processo dentro do GAN — é o indicador de que **a
lista inteira (não só o crédito) passou a ser gerenciada por um serviço externo** ("Gestão LC"),
reduzindo `LSTCASAM`/`LSTCOBS` a pouco mais que um cache/espelho local para as telas que ainda
precisam rodar dentro do GAN (bloqueio, impressão de AF, etc.).

---

## 11. Outros achados e anti-padrões

### 11.1 `NAVULSO := .t.` é gravado por praticamente todo caminho de AF
Como visto em §5.2, `EfetivarAF()` sempre grava `NAVULSO := .t.`, mesmo para o único caminho de
código que a documentação de ajuda da tela chama de "não avulso" (o fluxo de encerramento em massa,
§8.3, que também passa por `EfetivarAF` indiretamente). Isso sugere que o campo `NAVULSO`, apesar do
nome, não distingue de forma confiável "AF avulsa solicitada pelos noivos fora do calendário padrão"
de "AF gerada no encerramento normal" — **[INFERÊNCIA, carece de leitura completa de todos os
chamadores de `EfetivarAF` para confirmar se algum caminho passa `NAVULSO=.F.` por outra via, ex.
update direto de `encerralst()` antes do bug do §8.2]**.

### 11.2 `BBLOQ` — campo não documentado na Fase 1
Confirmado como `LOGICAL`, usado em `LC_BLOQUEIO()` (§9) e nos filtros dos jobs de importação do GC
(`WHERE ... (BBLOQ IS NULL OR BBLOQ<>1)`, `reimporta_lc.prg:46`) — o job de importação diária do GC
**pula listas bloqueadas**, o que é coerente com a lista bloqueada não dever gerar novos lançamentos
de crédito.

### 11.3 `reimporta_lc.prg` vs `reimporta_listas_casamento.prg` — duplicação com uma diferença de robustez
Os dois arquivos são quase idênticos (mesmo `#include`, mesma query, mesmo loop), mas `reimporta_lc.prg`
é estritamente mais recente e mais defensivo:
- Adiciona um `try/catch` ao redor de `Importa_lista()` (`reimporta_lc.prg:62-67`), enquanto
  `reimporta_listas_casamento.prg` chama a função direto (`reimporta_listas_casamento.prg:44`) — uma
  exceção não tratada ali derrubaria o job inteiro.
- Adiciona uma regra de **não rodar no dia 1º do mês** para não conflitar com outro job
  (`get_gc_balance.xhb`) e de usar uma data-base diferente no dia 2
  (**"Rotina nao executada devido execucao da get_gc_balance.xhb"**, `reimporta_lc.prg:19-25`).
- Chama `background("SIM")` (`reimporta_lc.prg:27`), sugerindo execução assíncrona/detached.

Os dois arquivos continuam presentes no repositório; não foi possível confirmar sem acesso ao
crontab/agendador qual dos dois está de fato agendado hoje — **[ponto para validação humana, ver §12]**.

### 11.4 `GeraXML` como efeito colateral onipresente
Praticamente toda escrita em `LSTCASAM`/`LSTCOBS` feita pela UI do GAN dispara `GeraXML(...)`
(`ganlib3.prg`, não lida em profundidade nesta rodada) para replicar a mudança ao site via webservice
— criação de item (`GeraXML(2,...)`), remoção de item (`GeraXML(5,...)`), cabeçalho (`GeraXML(1,...)`).
Isso significa que qualquer reescrita em Java que altere `LSTCASAM`/`LSTCOBS` sem replicar esse
webservice deixaria o site de e-commerce dessincronizado do GAN — ponto crítico de integração a
mapear antes de qualquer migração.

---

## 12. Pontos que exigem validação humana antes de reescrever em Java

1. **Arquitetura de duas camadas (§1).** Confirmar com o time de negócio/arquitetura se o serviço GC
   (Gestão de Créditos) é hoje realmente a fonte de verdade para saldo/bloqueio/extrato de **todas**
   as listas (antigas e novas), ou se ainda existem cenários em que o cálculo local sobre `LSTCASAM`
   é usado como fallback. Isso decide se a reescrita em Java precisa recriar a lógica fiscal completa
   ou apenas integrar com o GC como serviço externo.
2. **Ausência de limite de itens por lista (§2.4).** Nenhum controle de quantidade máxima de produtos
   foi encontrado no cadastro nem na manutenção posterior. Confirmar se essa é de fato a regra de
   negócio pretendida (lista sem limite) antes de assumir ausência de regra como "bug".
3. **`veriflst()`/`verifprodlst()` sem chamador (§6.1)** e **`ss_gan_remessa_lc()`/`est7_1p()` sem
   chamador localizável (§6.2)**. Como o GAN tem precedente de despacho de menu por nome de função em
   outras partes do sistema, recomenda-se confirmar com quem mantém os menus de produção (ou com
   acesso ao crontab do servidor) se algum desses três é de fato executado hoje, e por qual gatilho.
   Se nenhum rodar, é preciso identificar que outro mecanismo (não encontrado nesta leitura) preenche
   `NNFR4`/`NNFREM`/`NNFD4`/`NNFD5` em produção — ou assumir que esses campos estão órfãos há tempo
   indeterminado.
4. **Bug de SQL em `encerralst()` (§8.2).** Ainda que a função pareça não ter chamador, confirmar se
   ela já foi executada em produção em algum momento (ex. via execução manual/depuração) e se algum
   dado histórico de `LSTCASAM` ficou inconsistente por causa desse bug antes de descartar a
   necessidade de correção retroativa.
5. **Duplo sentido de `BSITUACAO=5` (§8.1)** — "Desativada" em `reimpaf()` vs. "Bloqueada" em
   `LC_BLOQUEIO()`. Confirmar se são de fato o mesmo estado de negócio ou se há um bug de sobreposição
   de códigos que precisa ser resolvido antes da modelagem em Java.
6. **Qual rotina implementa "Imprime AF Total" / o encerramento operacional real (§8.3).** Esta
   análise leu o texto de ajuda e a navegação de `acLstRemDev`, mas não o corpo de execução de cada
   opção do menu (`Case` de cada ação). Releitura dirigida necessária antes de modelar o fluxo de
   encerramento em Java.
7. **`reimporta_lc.prg` vs `reimporta_listas_casamento.prg` (§11.3).** Confirmar com o time de
   infraestrutura/agendamento qual dos dois jobs está de fato ativo no crontab de produção — manter os
   dois na reescrita seria perpetuar uma duplicação já identificada como resolvida a favor do mais novo.
8. **Módulo de Trocas como dono da devolução pós-entrega (§7.1, §7.3).** Esta análise não leu
   `trocas.prg` em profundidade (present apenas nos grep de `nnfr4`/`nnfrem`). Se a reescrita do módulo
   de Lista de Casamento incluir devolução, é necessário also mapear a parte de `trocas.prg` que trata
   documentos vinculados a `LSTCASAM` antes de considerar o fluxo de devolução compreendido por
   completo.
9. **`MQOperacaoGC`/`MQ_NovaLista` e o protocolo de mensageria (§1, §10).** Esta análise leu apenas o
   lado GAN (cliente) das chamadas à fila. O contrato completo do serviço GC (schema de mensagens,
   forma como ele persiste o histórico, política de retry/timeout do `Do While .t. ... MQErro`) está
   fora do código-fonte deste repositório e precisa ser levantado separadamente (provavelmente outro
   repositório/serviço) antes de decidir se a reescrita em Java vai consumir o GC via a mesma fila ou
   substituí-lo.
10. **Arquivos fora do escopo original que se mostraram centrais** (`ss_gan_gc_importa.prg`,
    `ss_gan_remessa_lc.prg`, `lst_encerra.prg`, trechos de `gan_1.prg`/`gan_23f.prg`/`trocas.prg`) —
    lidos apenas parcialmente/por grep dirigido nesta rodada. Uma segunda passada dedicada a esses
    arquivos é recomendada antes de considerar o domínio "Lista de Casamento" totalmente mapeado.
11. **`gan_23f.prg` (função `loja2`/`loja2_1..6`, em torno da linha 47568-50994).** Contém lógica de
    Lista de Casamento aparentemente legada (mesmo padrão de campos `NNF`/`NNFREM`/`NNFR4`), sem
    chamador localizado (`loja2(` não aparece fora da própria definição) — provável tela antiga
    substituída por `lcasam.prg`, mas não confirmado. Não vale a pena investir em entendê-la a fundo
    a menos que surjam evidências de que ainda está em uso.
