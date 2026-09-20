# Regras de Negócio — Emissão de Nota Fiscal de Venda (PDV / Caixa)

> Sistema GAN (xHarbour/Harbour sobre AIX, banco Oracle). Documento reconstruído por engenharia
> reversa do código-fonte (`*.prg`, raiz `PROBLEMASEMELHORIAS/gan2`), lendo o corpo real das
> funções (não apenas uso de campos). Segue o formato e padrão de qualidade de
> [00-cadastros-indice.md](00-cadastros-indice.md) (piloto aprovado da Fase 2) e usa como base de
> dados o modelo já documentado em
> [../data-model/01-fiscal-saida.md](../data-model/01-fiscal-saida.md) (FRSAID = cabeçalho NF de
> venda, FRSCOMP = itens, FR_NFE = controle de eventos NFe/NFCe/SAT/MFE).
>
> Toda regra cita a fonte (`arquivo.prg:linha` ou nome da função). Tudo que é dedução sem
> confirmação explícita no código está marcado **[INFERÊNCIA]**. Mensagens de erro/alerta são
> citadas literalmente sempre que possível, por revelarem a regra de negócio exata na própria
> interface do sistema. Cálculo de impostos (ICMS, ICMS-ST, IPI, PIS/COFINS, IBS/CBS, DIFAL, FCP)
> é **apenas referenciado** aqui — é escopo de outro documento/agente ("cálculo de impostos").

## ⚠️ Achados que exigem validação humana antes de reescrita

1. **Numeração de NF usa dois motores distintos e coexistentes**: sequence Oracle
   (`SQ_NOTAFISCAL_<filial>.nextval`) para filiais migradas, e contador legado em campo DBF
   (`SPARAMTO->PNF`, incrementado sob `RLock()`) para as demais, decidido por uma régua de
   parâmetro (`_SEQUENCES_INATIVAS`). Um sistema novo precisa de **uma única fonte de verdade**
   para numeração — replicar os dois mecanismos é desaconselhável. Ver seção
   [Numeração e série](#numeração-de-nf-e-série-regra-central).
2. **Rollover de série por decremento de caractere** (`GetSerie`, `ganlib2.prg:53677`): quando o
   número da NF ultrapassa o "último ID consultado" para a série corrente, o sistema troca
   automaticamente a série decrementando um caractere (ex.: `"X5"→"X4"`, `"U1"→"UN"`,
   `"UO"→"UM"`). É uma regra frágil e pouco óbvia — precisa confirmação do time fiscal sobre o
   propósito exato (parece ser um esquema de "blocos de numeração pré-alocados por série") antes
   de ser portada.
3. **Colisão de numeração tratada com retry silencioso** apenas para filiais `63`/`cCdSpCaj3()`
   com série `"U6"` e número ≤175 (`ganlib2.prg:11039-11046`): o sistema gera o próximo número e,
   se já existir em FRSAID **ou** ERENT com a mesma série, tenta de novo. Fora desse caso
   específico não há checagem de colisão — a numeração é confiada inteiramente ao lock do registro
   de parâmetros. Merece revisão de concorrência antes de portar para um ambiente Java
   multi-thread.
4. **Rejeição de NFC-e/SAT/MFE cancela a nota automaticamente no GAN** e tenta remontar o pedido
   com número novo (`EmiteCupomFiscal`, `caixa_lib.prg:40021-40216`). Esse "self-healing"
   automático é bastante complexo (mexe em `FCARPED`, `FCARP_CP`, `FCPGMULT`, `FRSERV_TMP`,
   Gestor de Crédito) e half-failure nesse fluxo pode deixar dados inconsistentes. Recomenda-se
   simplificar a máquina de estados no sistema novo, mas isso precisa de validação com o time de
   negócio fiscal/operações de loja.
5. **`gera_nota.prg` NÃO é a rotina de emissão de venda no PDV** apesar do nome sugestivo — é
   um utilitário de importação de notas de **entrada/transferência/devolução vindas do SAP** (EDI
   central de compras). Foi incluído no escopo original da tarefa por engano de nomenclatura; está
   documentado brevemente na seção [Arquivos investigados e descartados](#arquivos-investigados-e-descartados-do-escopo).
6. **`emiss_nfcompl.prg`/`emiss_nfcompl_new.prg` não emitem "nota complementar de venda"** no
   sentido operacional de PDV — são telas de **importação em lote de um arquivo texto** para gerar
   notas fiscais de **Complemento de ICMS** (tipo de documento `"CI"`), usadas pelo fiscal/back
   office para corrigir recolhimento de ICMS de notas já emitidas. Ver seção dedicada.

---

## Visão geral do fluxo de emissão (do fechamento da venda até a NF gravada/transmitida)

O fluxo típico de emissão de uma venda em loja segue a cadeia abaixo. A tela de caixa
(`caixa.prg`, fora do escopo desta leitura profunda, mas identificada como ponto de disparo — ver
`caixa.prg:6413`) chama `Gera_PKNota_Cx()` ao finalizar o pedido de venda (`FCARPED`). Este é o
orquestrador central chamado a partir de pelo menos 6 pontos diferentes do sistema: caixa normal
(`caixa.prg:6413`), autoatendimento (`caixa_at.prg:1764`), Click & Collect
(`caixa_lib.prg:43126`), faturamento via API de billing (`api-billing-invoice.prg:913`) e rotina
`ora_atu.prg:2530` (fonte: grep de `Gera_PKNota_Cx(` em todo o projeto).

`Gera_PKNota_Cx` (`caixa_lib.prg:18116-19398`) decide, para o pedido de venda em `FCARPED`/
`FCARP_CP`, **qual tipo de documento fiscal emitir** e chama a rotina correspondente:

1. **Validações preliminares de filial/tabela/cidade** (`caixa_lib.prg:18286-18318`): posiciona
   `FCADTAB`, `SCADGER`, `SCADCID` pela tabela/cliente do pedido; se algum não for encontrado,
   monta uma string de erro (`x`) listando o que faltou (`'tabela '`, `'cliente '`, `'cidade '`,
   `'nop '`) e mostra na tela `'pedido: '+strzero(fcarped->cped,7)+' c/erro em: '+x+' tecle algo...'`
   (`caixa_lib.prg:18299-18308`) — **a venda não prossegue** enquanto o cadastro não estiver
   completo (fonte: `caixa_lib.prg:18299-18309`).
2. **Bloqueio por filial em inventário**: se a filial estiver na lista de filiais em inventário
   (`_inv`, via `montainv()`), mostra `"Esta Unidade esta'em INVENTARIO, nao posso fazer
   N.FISCAL..."` e a nota não é gerada (`caixa_lib.prg:18310-18313`).
3. **Bloqueio de filial específica "17" após data de corte**: se `ffir=='17'` e a data atual for
   `>= 31/07/2006`, mostra `" Filial bloqueada para emissao de Nota Fiscal ^ Caso necessario favor
   entrar em contato com o Inventario (Takashi, Rafael, Genilson) ou Fiscal (Sheiti). Obrigado."`
   (`caixa_lib.prg:18314-18317`) — **[INFERÊNCIA]** parece uma filial descontinuada/histórica
   ("Seidel"), regra provavelmente obsoleta mas ainda presente no código; mesma trava aparece em
   `GeraNf` (`ganlib1.prg:20465-20467`).
4. **Decisão do canal de emissão**: `PodeEmitirCupom()` + verificação de filial NFC-e/SAT/MFE/ECF
   decide entre emitir **cupom fiscal eletrônico** (NFC-e, SAT, MFE ou ECF antigo) ou uma **NF-e
   completa** (VN/VF/VM/RM conforme o tipo de venda). Ver seção
   [Decisão do tipo de documento fiscal](#decisão-do-tipo-de-documento-fiscal-a-emitir).
5. Conforme o canal escolhido, chama `EmiteCupomFiscal()` (cupom/NFC-e/SAT/MFE) **ou**
   `GeraNF()`/`ImprNF()` (nota fiscal completa) — ambos descritos nas seções seguintes.
6. Após a emissão, grava o número/série resultante no romaneio/expedição via `GravaNf_rec()`, pode
   imprimir a 2ª via (VN) automaticamente conforme regra de contribuinte (`Fil_ImprVNAutom`), e
   trata devoluções de crédito de Lista de Casamento via "Gestor de Crédito" (MQ).

(Fonte: `caixa_lib.prg:18116-19398`, função `Gera_PKNota_Cx`.)

---

## Decisão do tipo de documento fiscal a emitir

A escolha entre **cupom fiscal eletrônico** (ECF/NFC-e/SAT/MFE) e **nota fiscal completa** (VN
impressa — "Venda Normal"/"Via Impressa"/DANFE) depende da configuração da filial e do tipo de
cliente:

- `GetFilialNFCE(ffir)`, `GetFilialSAT(ffir)`, `GetFilialMFE(ffir)`, `GetFilialECF(ffir)` — funções
  de parametrização (não lidas em profundidade, prováveis leituras de régua por filial) definem
  qual **canal fiscal** a filial usa. A ordem de prioridade testada em `Gera_PKNota_Cx`
  (`caixa_lib.prg:18410-18420`) é: **NFC-e → SAT → MFE (com contingência NFC-e) → MFE puro → ECF
  legado**.
- Se o cliente do cupom for **Pessoa Jurídica** (`scadger->rpessoa == "J"`), a emissão de
  cupom/NFC-e/SAT/MFE é **desviada para nota fiscal completa** ("irá emitir nota direto") —
  `caixa_lib.prg:18411,18413,18415,18417`: `lEmiteNFCe := ... .and. scadger->rpessoa<>"J"` (mesmo
  padrão repetido para SAT/NFCe-contingência/MFE).
- Regra adicional para **filiais tipo CD ("centro de distribuição") que também vendem no balcão**
  (régua `_filsocd`/`_filcd`): se o cliente é Pessoa Física, **ou** Pessoa Jurídica não-contribuinte
  do ICMS (RME) ou marcado como "PAF forçado", força emissão de NF-e completa em vez de cupom
  (`caixa_lib.prg:18384-18390`).
- Regra de **Ultra Fast / entrega em 30 minutos** (`_EXCFILIALULTRAFAST`, `IsPed30min`,
  `eh_Ultra_Fast_NFCE`): quando a filial não tem PDV fiscal ativo (ECF/NFC-e/SAT/MFE) ou está na
  régua de exceção, força NF-e completa em vez de cupom mesmo que a filial normalmente emitisse
  cupom (`caixa_lib.prg:18395-18399`).
- `DeveEmitirNFe(cChavePed)` (`caixa_lib.prg:25505-25572`) força emissão de **NF-e completa** (em
  vez de cupom) quando:
  - o pedido é da filial `75`, `76` ou `77` **[INFERÊNCIA — provavelmente filiais de e-commerce /
    matriz]**, ou a condição de pagamento é `VL` (venda a prazo/leasing?) ou `BB` (Banco do
    Brasil), **ou**
  - a filial está na régua `_filcd` (CD que também vende) e a venda **não é retirada na loja**
    (é entrega futura), **ou**
  - o pedido tem **celular pós-pago vinculado** (telefone/DDD cadastrado em `FCARP_CEL`/
    `FCPED_CEL`) — regra de contrato de operadora que exige NF completa em vez de cupom.
- `PodeEmitirCupom(cFilialCx, cCPF_Cupom, lVENDA_CONSUMIDOR, nValorTotal, lMostraMsg, cChavePed)`
  (`caixa_lib.prg:40376-40423`) aplica **limites de valor por legislação estadual**:
  - **NFC-e sem CPF/CNPJ identificado**: limite de **R$ 10.000,00**. Mensagem exata: `"Devido a
    legislacao fiscal do estado para emissao da NFC-e^nao e' permitido a venda em Cupom Fiscal
    acima de R$ 10.000,00^ao Consumidor nao identificado."` (`caixa_lib.prg:40381-40384`).
  - **NFC-e com identificação**: limite é o **maior valor entre R$ 10.000 e a régua
    `_VALOR_LIM_VDA_NFCE`** (`Max(10000, Val(regua("_VALOR_LIM_VDA_NFCE")))`,
    `caixa_lib.prg:40387`). Mensagem: `"Devido a legislacao fiscal do estado para emissao da
    NFC-e^nao e' permitido a venda em Cupom Fiscal acima de R$ <valor>."` (`caixa_lib.prg:40389-40392`).
  - **SAT/MFE**: limite fixo de **R$ 10.000,00**, mensagem: `"Devido a legislacao fiscal do estado
    para emissao da CF-e SAT^nao e' permitido a venda em Cupom Fiscal acima de R$ 10.000,00."`
    (`caixa_lib.prg:40402-40408`).
  - **ECF legado, apenas para filiais de São Paulo** (régua `_filsp`): limite de R$ 10.000,00,
    mensagem: `"Devido a legislacao fiscal do estado de Sao Paulo,^nao e' permitido a venda em
    Cupom Fiscal acima de R$ 10.000,00."` (`caixa_lib.prg:40415-40419`).
  - Em todos os canais eletrônicos, mesmo dentro do limite de valor, `PodeEmitirCupom` ainda chama
    `!DeveEmitirNFe(cChavePed)` — ou seja, mesmo uma venda de baixo valor pode ser desviada para
    NF-e completa pelas regras acima (celular pós-pago, CD com entrega futura etc.).
- Documento não-fiscal `"MF"` (Movimento Financeiro — provável nota de concessão de crédito/troca
  sem efeito fiscal): `GeraNf` converte `strTipNF` de `"VF"` para `"MF"` quando o pedido é
  "movimentação futura não fiscal" ou tem condição de pagamento de "concessão de crédito"
  (`ganlib1.prg:20448-20450`) — **este tipo de documento nunca gera XML de NF-e**
  (`ganlib3.prg:17316-17320`: `If frsaid->stipdoc == "MF" ... Return .F.`).

**[INFERÊNCIA]** Os tipos de documento de saída de venda observados no código (`STIPDOC` de
FRSAID) incluem pelo menos: `VN` (venda normal via cupom+DANFE), `VF`/`VM` (venda fatura/venda
matriz — nota completa), `XF` (documento não fiscal - provavelmente "eXtra Fiscal"), `MF`
(movimento financeiro não fiscal), `RM`/`R4`/`R5` (remessas), `N1`/`N3` (não esclarecido no
código lido), `RU` (bonificação/"BONIFV"), `W1`/`W3`/`W5` (Fast Incentivos). Confirmar significado
exato de cada sigla com o time fiscal antes de portar a lógica condicional baseada nelas.

(Fontes: `caixa_lib.prg:18376-18421` [`Gera_PKNota_Cx`], `caixa_lib.prg:25454-25572`
[`Fil_ImprVNAutom`/`DeveEmitirNFe`], `caixa_lib.prg:40376-40423` [`PodeEmitirCupom`],
`ganlib1.prg:20446-20512` [início de `GeraNf`].)

---

## Emissão de cupom fiscal eletrônico (NFC-e / SAT / MFE / ECF legado)

### Orquestração — `EmiteCupomFiscal` (`caixa_lib.prg:39784-40268`)

1. Determina novamente o canal (NFC-e/SAT/MFE) a partir da filial (`GetFilialNFCE`/`GetFilialSAT`/
   `GetFilialMFE` + `NFCE_ConsultaContingencia`).
2. Se algum canal eletrônico está ativo: opcionalmente salva uma **cópia completa do pedido em
   memória** (cabeçalho `FCARPED`, itens `FCARP_CP`, condições de pagamento `FCPGMULT`, recnos de
   `HEX_EST` associados) — isso serve para **restaurar o pedido com um novo número** caso a
   emissão seja rejeitada (`caixa_lib.prg:39852-39960`).
3. Chama `ImprCupon(...)` — rotina de impressão/gravação do cupom em si (não lida em profundidade;
   grava o registro em `CUPON` e o número retorna em `nretcupon`).
4. Para cada nota gerada (pode haver mais de uma, ex. 2 NF com CFOPs diferentes no mesmo pedido),
   chama `EnviaXMLCupom(...)` — gera o XML fiscal e aguarda/consulta a aprovação da SEFAZ.
5. **Se `EnviaXMLCupom` falhar para qualquer nota**: todo o cupom é considerado com erro. Para cada
   nota com erro:
   - Chama `Cancela_NF("S", cNumNFe, .t., "PROCESSO DE CANCELAMENTO AUTOMATICO DO CUPOM
     REJEITADO", .t.)` — **cancelamento automático e silencioso** no GAN
     (`caixa_lib.prg:40024-40027`).
   - Se o cancelamento também falhar, mostra `"Nao foi possivel cancelar o Cupom Fiscal: "+Str(nº,6)`
     (`caixa_lib.prg:40056`).
   - Se configurado (régua `_IMP_CUPOM_CANCELADO` ≠ "NAO"), **reimprime o cupom cancelado**
     (`emiteNFCe`/`emiteSAT`) para o cliente levar como comprovante do cancelamento
     (`caixa_lib.prg:40028-40035`).
   - Se `lRestauraPedido` estava ativo: **restaura o pedido inteiro sob um número novo**
     (`PegaId("FCARPED", ...)`), recopiando cabeçalho e itens salvos no passo 2, reabrindo o
     estoque reservado (`dqte_res:=0`, `dpack:=.f.`) e tentando re-packear
     (`caixa_lib.prg:40119-40214`). Mensagens finais ao operador, conforme o resultado do
     re-pack:
     - Sucesso total: `"Recuperado o Pedido de Venda e ja Packeado^"+<chave>`.
     - Falta capturar hexadecimal (produto com número de série/IMEI, ex. celular) e é retirada:
       `"Recuperado o Pedido de Venda e sera necessario capturar os hexas novamente^"+<chave>`.
     - Falha geral de pack: `"Recuperado o Pedido de Venda e sem pack, sera necessario revisa-lo^"+<chave>`.
   - Caso o pedido fosse "M1" (**[INFERÊNCIA]** provável fluxo de marketplace/parceiro tipo "M1"),
     a restauração automática não é possível: `"Pedido de Venda e' M1 sera necessario gerar
     novamente^"+<chave>` (`caixa_lib.prg:40068-40071`).
6. Se **não** houve erro de emissão, chama `ImprRU(lEhCaixa)` — impressão do RU (recibo/romaneio,
   **[INFERÊNCIA]**).

### `EnviaXMLCupom` — geração/envio por canal (`caixa_lib.prg:40291-40372`)

Função central que, por tipo de emissão, chama `Gera_nfe()` (gera e enfileira o XML) e depois a
rotina de impressão específica:

- **`"NFCE"`**: `Gera_nfe("C", cNumNfe, nTPNFE_SAIDA)` → se ok e não há hexa (IMEI) pendente,
  `VerificaStatusArquivo(...)` (polling do retorno SEFAZ) → se aprovado, `emiteNFCe(...)` (impressão
  do DANFE-NFCe).
- **`"MFE"`**: fluxo mais longo — se configurado o envio VFPE (régua `_MFE_GERA_VFPE`), primeiro
  envia dados de pagamento ao equipamento MFE (`NDD_Info_Pagto_VFP` passos 1 e 2), depois gera e
  envia o XML fiscal (`Gera_nfe("T", ...)`), confirma status
  (`VerificaStatusArquivo_MFE`), imprime (`emiteSAT`), e por fim envia o "resultado fiscal" de volta
  ao VFPE (passo 5).
- **Caso padrão (SAT)**: `Gera_SAT(cNumNFe, nNumCx)` e, se ok e sem hexa pendente, `emiteSAT(...)`.
- Em todos os casos, se houver **hexa (IMEI/serial) pendente de captura**, a função retorna sem
  imprimir — a nota fica registrada mas aguardando a captura do IMEI na tela de separação (ver
  seção [Pendência de captura de IMEI](#pendência-de-captura-de-imei-hexadecimal)).

(Fonte: `caixa_lib.prg:39784-40372`.)

---

## Geração da nota fiscal completa (`GeraNf` — VN/VF/VM/RM/etc.)

`GeraNf` (`ganlib1.prg:20288-25298`, ~5.000 linhas) é a rotina mais extensa do domínio e cobre
**todos os tipos de nota de venda completa** (parâmetro `strTipNF`): `XF` (não fiscal), `MF`
(movimento financeiro), `VF`/`VM` (venda), `R4`/`R5`/`RM`/`N1`/`N3` (remessas — venda futura /
corporativo), `RU`/`W1`/`W5`/`W3` (bonificação / Fast Incentivos). Chamada por `Gera_PKNota_Cx`
(`caixa_lib.prg:18819`) e diretamente por `gan_5d.prg:9731` (fluxo específico de garantia com nota
fiscal no financeiro/caixa geral).

### Validações antes de gravar a nota (resumo, não exaustivo dado o tamanho da função)

- **Tipo de NF desconhecido**: se `strTipNF` não existir em `ECADMOV`, erro `"Nao encontrei este
  tipo de Nota Fiscal."` (`ganlib1.prg:20508-20510`).
- **Tipo de NF fora da lista suportada** por este módulo (`"XF MF VF R4 R5 RM RU N1 N3 W1 W5 W3"`):
  erro `"Este modulo imprime somente NF XF MF VF R4 R5 RM N1 N3 RU W1 W5 e W3."`
  (`ganlib1.prg:20511-20512`).
- **Pedido não encontrado** em `FCARPED`: erro `"Nao encontrei o pedido <emp>.<fil>.<tab>.<ped>"`
  (`ganlib1.prg:20522-20524`).
- **Filial em inventário**: mesma trava de `Gera_PKNota_Cx` — `"Filial em inventario, nao posso
  gerar a Nota Fiscal..."`, ou, se sem tela (processo em lote), grava log
  `log_rem_ant(...,"Filial em inventario")` e **não gera a nota** (`ganlib1.prg:20458-20464`).
- **Filial "17" bloqueada após 31/07/2006** — mesma mensagem descrita na seção de `Gera_PKNota_Cx`
  (`ganlib1.prg:20465-20467`).
- **Filial "17" bloqueada para tipos VM/XF/MF/VF/N1**: `"Bloqueada emissao de VM, XF, MF, VF e N1
  na Filial Seidel."` (`ganlib1.prg:20470-20472`) — **[INFERÊNCIA]** "Seidel" parece ser o
  apelido/codinome histórico da filial 17.
- **Prevenção de emissão duplicada concorrente** (`ganlib1.prg:20476-20490`): para tipos `MF`,
  `VM`, `VF`, se a régua `_BLOQNFDUPLICADA` estiver ativa e a tabela do pedido não estiver isenta
  (`_BLOQTABNFDUPLICADA`), a função checa se já existe um registro em `STATUS_NF_VENDA` para a
  mesma chave de pedido (emp+fil+ped+tab). Se sim, **aborta silenciosamente** (loga em
  `erro_nf` e `Return 0`) — proteção contra dois processos tentando emitir a mesma venda ao mesmo
  tempo (ex. duplo clique, ou reprocessamento concorrente). Se não existir, insere o registro com o
  callstack atual antes de prosseguir. **[INFERÊNCIA]** este registro provavelmente é removido em
  algum ponto posterior não capturado nesta leitura — checar se há liberação/expiração desse lock
  lógico antes de portar (risco de "trava permanente" se o processo abortar entre o insert e a
  remoção).
- **Produto sem preço**: para cada item do pedido, se `dunit=0`, acumula erro `"O produto <cod>
  possui valor zerado."` (`ganlib1.prg:20728-20730`).
- **Produto sem separação física (pack) e fora do Just-In-Time**: `"O produto <cod> nao possui
  pack e nao participa do Just In Time."` (`ganlib1.prg:20732-20734`) — ou seja, a nota fiscal só é
  emitida depois que a mercadoria foi fisicamente separada/conferida no estoque (ou está marcada
  como item "just in time", que dispensa separação prévia), exceto para os tipos `XF`/`MF`/`VF`/`W3`.
- Existem, adicionalmente, checagens específicas para remessas (`R4`/`R5`/`RM`/`N3`) contra a
  tabela de venda futura `TLOJVF`/`TLOJFAT` — ex. `"RM sendo emitida: ..."` (duplicidade em
  processamento), `"Ja possui RM emitida: ..."`, `"Nao encontrei o registro da VF ou MF no
  cadastro."`, `"Todas as remessas ja foram emitidas."`, e um caso de erro operacional grave:
  `"Emissao de NF de Remessa foi interrompida durante o processamento. Entre em contato com o
  Suporte TI para inutilizar a NF."` (`ganlib1.prg:20566-20634`) — este último indica que existe um
  cenário conhecido de **nota "travada no meio" (`fflag==9`) que exige intervenção manual de TI**
  para inutilizar o número na SEFAZ.

### Gravação do cabeçalho (`FRSAID`) e obtenção do número/série

Após todas as validações passarem (`strErro` vazio), a função entra em loop (`do while .t.`,
`ganlib1.prg:21262`) que:

1. Obtém o próximo número via `PegaID(...)` — ver detalhes na seção
   [Numeração de NF e série](#numeração-de-nf-e-série-regra-central). A tabela de sequência usada
   depende do tipo de nota: `"DOCNAOFISCAL"` para `XF`, `"MOVFIN_MF"` para `MF`, `"NOTAFISCAL"`
   para os demais (`ganlib1.prg:21264-21270`).
2. Obtém a série via `GetSerie(...)`, também dependente do tipo (`XF`→série não-fiscal,
   `MF`/`MD`→série específica, demais→série padrão) (`ganlib1.prg:21348-21354`).
3. Regras específicas de **Lista de Casamento** (tabela `"LC"`) recalculam o endereço/UF de
   entrega e podem trocar o CFOP se a UF de entrega mudou (`ganlib1.prg:21274-21323`).
4. Grava o registro `ADD_REC`/`REPL` em `FRSAID` com dezenas de campos (cliente, vendedor, condição
   de pagamento, série, número, tabela, filial, subcódigo de movimento etc.) —
   `ganlib1.prg:21361-214xx` (ver também campos documentados em
   [01-fiscal-saida.md](../data-model/01-fiscal-saida.md)).
5. Popula os itens em `FRSCOMP` a partir de `FCARP_CP` com o detalhamento tributário completo
   (ICMS, ICMS-ST, IPI, PIS, COFINS, FCP, DIFAL, e campos de Reforma Tributária IBS/CBS) — **o
   cálculo desses valores é matéria do documento de "cálculo de impostos"**, não detalhado aqui.

(Fonte: `ganlib1.prg:20288-25298`, função `GeraNf`.)

---

## Numeração de NF e série (regra central)

A obtenção do próximo número de documento é centralizada em `PegaId(cTabela, cFilial, pTabela,
nEmpresa, lSemMsg, lDocNaoFiscal, lMovFin_MF)` (`ganlib2.prg:10936-11902`). A função funciona como
um "gerador de sequência genérico" usado para **dezenas de tipos de documento** do sistema (não só
NF de venda) — os `Case` relevantes para o escopo desta análise são:

- **`"NOTAFISCAL"`** (número de NF de venda comum — VF/VM/RM etc.):
  - Se a régua `_SEQUENCES_INATIVAS` **não** contém `"NOTAFISCAL"` **e** existe a sequence Oracle
    correspondente (`ExisteSequence`), usa `SELECT SQ_NOTAFISCAL_<filial>.nextval FROM dual`
    (`ganlib2.prg:11000-11014`) — caminho "moderno" pós-migração Oracle.
  - Caso contrário (modo legado / filial ainda não migrada), usa contador em `SPARAMTO->PNF`:
    trava o registro (`RLock`), incrementa (`if pnf+1>999998, então 1, senão pnf+1` — ou seja, **o
    contador reinicia em 1 ao ultrapassar 999998**), grava e destrava
    (`ganlib2.prg:11029-11061`).
    - **Regra especial de colisão** para filiais `"63"` e `cCdSpCaj3()` (CD Cajamar) com série
      `"U6"` e número ≤175: antes de aceitar o número gerado, verifica se **já existe** um
      registro com essa chave em `FRSAID` **ou** `ERENT` (entrada); se existir, o loop tenta
      novamente (incrementa de novo) até achar um número livre (`ganlib2.prg:11039-11046`). Fora
      desse caso pontual, **não há verificação de colisão** — o sistema confia inteiramente no
      lock do registro de parâmetros para evitar duplicidade.
  - Se a filial não tiver registro em `SPARAMTO`, mensagem: `"Nao foi encontrado o registro dos
    parametros da filial <fil>. Avise o CPD..."` (repetida em praticamente todos os `Case` da
    função).
- **`"DOCNAOFISCAL"`** (usado para o tipo `XF`) e **`"MOVFIN_MF"`** (usado para o tipo `MF`): mesmo
  padrão dual sequence-Oracle/contador-DBF, mas usando campos distintos de `SPARAMTO`
  (**[INFERÊNCIA]**, prováveis `PNF_...` específicos não confirmados no trecho lido).
- Outros `Case` (`"NFSERVICO"`, `"NFS2"`, `CUPON*`, `"TROCAS"`, `"NETMAIL"`, `"DOCINT"`,
  `"TRANSACAO"`/`"ID_INCOMM"` etc.) seguem o mesmo padrão geral, fora do escopo de venda mas
  relevantes caso o novo sistema precise gerar os mesmos tipos de sequência (ex. número de cupom
  fiscal ECF em `PCUPON`, com rollover em 999999).
- **Esgotamento de sequência**: para `"DOCINT"` (documento interno), se a sequência ultrapassar
  999.999.998, e a filial não for `63`/CDSPCaj3, mostra `"Avise o Suporte Tecnico de TI sequencia
  de documento interno estourada, doc.NAO PROCESSADO!!!"` e aborta (`ganlib2.prg:11302-11306`) —
  para as filiais especiais, tenta reaproveitar um número "vago" da tabela `FREMCONT`
  (`USADO=" "`) antes de desistir.
- Ao final, se `lSemMsg` for falso e o valor obtido não for numérico nem caractere, mostra `"Nao
  existe a tabela <cTabela> no cadastro de IDs"` (`ganlib2.prg:11896-11900`).

### Série (`GetSerie`, `ganlib2.prg:53677-53850+`)

A série retornada depende do tipo de documento (`cModFiscal`/`lDocNaoFiscal`/`lMovFin_MF`/
`lMovCancTroca`) e é lida de um campo específico de `SPARAMTO` por filial: `PSERIE` (padrão),
`PSERIE_DNF` (não fiscal), `PSERIE_MF` (movimento financeiro), `PSERIE_SAT`, `PSERIE_NFC`,
`PSERIE_CT` (cancelamento/troca).

**Regra de rollover de série** (aplicada a todos os tipos): a função compara o próximo número já
obtido (`p_Nf`, via `ConsultaId(<tipo>, filial)` — **[INFERÊNCIA]** provavelmente "maior número já
usado/consultado para essa série") contra um limite; se ultrapassado, **decrementa/altera a série
automaticamente**:
- Série padrão `"U1"` → vira `"UN"`; série `"UO"` → vira `"UM"` (casos especiais hardcoded).
- Série terminando em `"A"` → vira dígito `"9"` da mesma letra-base (ex. `"XA"→"X9"`).
- Série terminando em dígito >1 → decrementa o dígito (ex. `"X5"→"X4"`).
- Caso contrário → decrementa o caractere final via tabela ASCII (`Chr(Asc(...)-1)`).

Isso configura um esquema de **blocos de numeração por série que se esgotam e trocam
automaticamente de letra/dígito**, sem intervenção do operador. **[INFERÊNCIA — precisa
confirmação do time fiscal]**: provavelmente corresponde a blocos de numeração pré-impressos ou
pré-autorizados na SEFAZ, remanescente de um tempo em que a numeração era controlada por talão
físico; hoje, com sequence Oracle, pode ser regra semi-obsoleta mas ainda executada em produção
para filiais não migradas ou para o cálculo do "range corrente" da série ativa.

(Fontes: `ganlib2.prg:10936-11902` [`PegaId`], `ganlib2.prg:53677-53850+` [`GetSerie`].)

---

## Pendência de captura de IMEI (hexadecimal)

Produtos com número de série obrigatório para a NF (celulares — régua `_HEXA`) podem ter a
emissão da NF-e **suspensa até a captura do IMEI** na tela de separação de produtos:

- `Gera_Nfe` verifica, para tipos de documento na régua `_NFENTREGA_CLI` + `"RU"`, se o pedido é
  retirada ou "Ultra Fast/30min" e, nesses casos, chama `PedidoTemHexaPendente(...)`
  (`ganlib3.prg:17373-17393`). Se houver pendência, a nota **ainda é gravada e o XML gerado**, mas
  a atualização de status usa `m->cSTATUS := IIf(lHexaPendente,"7","0")` — **status `"7"` =
  "Aguardando Captura de IMEI"** em vez de `"0"` (pendente normal de envio) (`ganlib3.prg:17678`).
- Quando `lHexaPendente=.t.`, `EnviaXMLCupom` retorna sem chamar a impressão
  (`emiteNFCe`/`emiteSAT`) — a nota fica "presa" aguardando (`caixa_lib.prg:40302-40369`).
- Ao usuário, se aplicável, é mostrada a mensagem: para cupom (SAT/MFE):
  `"Existe pendencia de captura de IMEI para esta venda ^e so sera emitido o cupom apos a captura
  pela^tela de Separacao de Produto!"`; para NF-e completa: `"Existe pendencia de captura de IMEI
  para esta nota fiscal ^e so sera aprovada na Sefaz apos a captura pela^tela de Separacao de
  Produto!"` (`ganlib3.prg:17763-17779`).
- Também atualiza `FCARP_EXPRESS` com status `"15"` ("Aguardando Captura de IMEI") para pedidos do
  fluxo Ultra Fast (`ganlib3.prg:17682-17689`).

(Fonte: `ganlib3.prg:17373-17393, 17678-17689, 17763-17779`.)

---

## Geração e transmissão do XML da NFe/NFC-e/CF-e SAT (`Gera_Nfe`)

`Gera_Nfe(cTipoNota, cNota, cTipoArquivo, ...)` (`ganlib3.prg:17147-17786`) é o motor que monta o
XML fiscal e o envia para processamento. Parâmetros centrais:

- `cTipoNota`: `"E"` (entrada), `"S"` (saída/NF-e), `"R"` (serviço/NFS-e), `"C"` (saída/NFC-e),
  `"T"` (saída/CF-e SAT-MFE).
- `cTipoArquivo`: `1`=Emissão, `2`=Cancelamento, `3`=Inutilização, `4`=Cancelamento por
  substituição (NFC-e apenas).

### Passo a passo (emissão, `cTipoArquivo==1`)

1. Posiciona os dados da nota (`Posiciona_dados_NF_Saida`/`Entrada`/`Servico`) conforme o tipo.
2. **Valida a consistência do tipo de documento com o "modelo fiscal" gravado em FRSAID**:
   - Se `cTipoNota=="S"` mas `frsaid->smod_fisc` não está vazio (a nota é NFC-e/SAT, não NF-e
     comum), aborta com `"Funcao GERA_NFE somente gera o XML de NF-e"`
     (`ganlib3.prg:17330-17336`).
   - Se `cTipoNota=="T"` mas o modelo fiscal não é SAT, aborta com `"Funcao GERA_NFE somente sera
     XML de CF-e SAT"` (`ganlib3.prg:17351-17358`).
   - Se `cTipoNota=="C"` mas o modelo fiscal não é NFC-e, aborta com `"Funcao GERA_NFE somente sera
     XML de NFC-e"` (`ganlib3.prg:17359-17366`).
   - Documento tipo `"MF"` (não fiscal) **nunca** gera XML — retorna `.F.` silenciosamente
     (`ganlib3.prg:17316-17320`).
3. Determina se o envio será via **NDDigital** ou **Neogrid** (`GetXMLNfeViaNDDigital`/
   `GetXMLNfceViaNDDigital`/`GetFilialMFE`) — dois provedores/integradores concorrentes de
   transmissão fiscal usados conforme a filial (`ganlib3.prg:17297-17304`).
4. Monta o XML em memória chamando, em sequência: `Gera_Nfe_Cabecalho` (ide/chave de acesso),
   `Gera_Nfe_Emitente`, `Gera_Nfe_Destinatario`, `Gera_Nfe_Itens` (**cálculo de impostos por item —
   fora de escopo aqui**), `Gera_Nfe_Total`, `Gera_Nfe_Transporte`
   (`ganlib3.prg:17499-17511`).
5. Monta o nome de arquivo do XML (`NomeArquivoNFE`) e grava o conteúdo:
   - Se via ESB (`_ESB_GERAXML_NEOGRID`=TRUE): envia para uma **fila de mensageria** (`cFila`:
     `"NFCE_NDD"`/`"NFE_NDD"` via NDDigital, ou `"NFCE_CONC"`/`"NFCE_INTG"`/`"NFE"` via Neogrid,
     dependendo se a filial usa concentrador) (`ganlib3.prg:17564-17588`).
   - Senão, grava o XML como **arquivo físico** no diretório do integrador e ajusta permissão
     `chmod 666` (`ganlib3.prg:17590-17604`).
6. Se `cTipoNota=="T"` (SAT/MFE), grava/atualiza o registro em `FR_SAT` (tabela específica desse
   canal, com XML em Base64 e `STATUS` inicial `"7"` se hexa pendente, senão `"0"`)
   (`ganlib3.prg:17616-17670`).
7. Para os demais tipos, grava/atualiza o registro de controle em **`FR_NFE`** via `GravaFR_Nfe(...)`
   — este é o "livro de eventos" documentado em
   [01-fiscal-saida.md § FR_NFE](../data-model/01-fiscal-saida.md) (`ganlib3.prg:17717`).
   Adicionalmente, para emissão de NFC-e (`cTipoArquivo==1 .and. cTipoNota$"C/T"`), grava o XML
   completo na tabela `E_XML_NFE` (Oracle CLOB) via `Grava_XML_NFE(...)` (`ganlib3.prg:17719-17728`).
8. Se a chave da NFe (`cIdNfe`) ficou vazia por algum motivo, mensagem: `"Chave da NFE esta
   vazia !"` (`ganlib3.prg:17733`) e a função retorna falso.
9. Para vendas (`cTipoNota$"S/C/T"`) com sucesso, integra com o **"limitador de pedidos"**
   (controle de capacidade logística) via `Add_Limite_Pedido(...)`, associando a data de entrega
   prevista à nota recém-emitida (`ganlib3.prg:17738-17759`).
10. Se havia pendência de IMEI (`lHexaPendente`), a função **força o retorno como falso** mesmo
    tendo gravado a nota (mensagens já descritas na seção anterior) — ou seja, do ponto de vista
    do chamador, `Gera_Nfe` só retorna sucesso quando a nota está realmente pronta para
    transmissão (`ganlib3.prg:17763-17779`).

### Cabeçalho / chave de acesso (`Gera_Nfe_Cabecalho`, `ganlib3.prg:21943-22306`)

Monta a tag `<ide>` do XML: UF, código numérico da NF (`cNF`), natureza da operação, modelo (`55`
NF-e / `65` NFC-e), série, número, data/hora de emissão com timezone (`RetDtHrVerao`), tipo de
operação (entrada/saída), indicador de operação interna/interestadual
(`IdOperacaoSaida`→`idDest`), tipo de impressão do DANFE, **tipo de emissão** (`tpEmis`, default
`"1"`=normal — outros valores indicariam contingência offline, não vistos sendo setados
explicitamente no trecho lido, **[INFERÊNCIA]** contingência de SEFAZ indisponível pode não estar
implementada como "tpEmis alternativo" neste código, e sim tratada via o mecanismo de fila/retry
descrito adiante), finalidade da NFe (`finNFe` — normal/complementar/ajuste/devolução — campo
`SFINNFE` em FRSAID, ver modelo de dados), indicador de consumidor final e de presença do
comprador, e referência a NF-e anterior (devoluções, `NFref`) ou a cupom fiscal vinculado
(`refECF`, para migração ECF→NF-e). Contém tratamento extenso e recente (2025/2026) para o
**"Operador Logístico Fast Shop"** (`DMND0001872`) que rebalanceia a filial emitente/destinatária
em determinados fluxos (`ganlib3.prg:22073-22077, 22146-22245`) — funcionalidade de logística
terceirizada, fora do núcleo fiscal.

(Fonte: `ganlib3.prg:17147-17786` [`Gera_Nfe`], `ganlib3.prg:21943-22306` [`Gera_Nfe_Cabecalho`].)

---

## Confirmação de aprovação / contingência / rejeição

### Polling de status (`VerificaStatusArquivo`, `caixa_lib.prg:39535-39712`)

Após enviar o XML (via `EnviaXMLCupom`→`Gera_nfe`), o operador de caixa vê uma tela de espera
("Aguardando o retorno para impressao do cupom / Capturando dados do Cupom Fiscal No. X") enquanto
o sistema consulta `FR_NFE->STATUS` em loop:

- **`"0"`** = pendente. Se configurado um tempo de reenvio (régua `_NFCE_SLEEP_REENVIO`) e esse
  tempo já passou sem resposta, **reenvia automaticamente** o XML (`Gera_nfe(...)` de novo) —
  mecanismo de retry para timeout de comunicação (`caixa_lib.prg:39617-39628`).
- **`"1"` ou `"6"`** = aprovado → sai do loop com sucesso (`caixa_lib.prg:39630-39632`).
- **`"2"` ou `"3"`** = **rejeitado**. Monta mensagem com o código/motivo de rejeição
  (`fr_nfe->cStat` + `fr_nfe->ULTIMAOBS`), quebrando em linhas de até 60 caracteres para exibição.
  Mensagem final: `"O Cupom sera CANCELADO devido a rejeicao na emissao:^<motivo>"`
  (`caixa_lib.prg:39649`). Casos especiais:
  - Se o motivo contém `"NFCE DESABILITADA"` (via NDDigital), acrescenta: `"Foi Desabilitado o
    processo de Contingencia da Sefaz sera necessario refaturar o pedido de venda!"`
    (`caixa_lib.prg:39652-39655`) — indica que existe (ou existiu) um **modo de contingência**
    gerenciado pelo integrador NDDigital que, quando desligado, força reprocessamento manual da
    venda.
  - Se o código de rejeição (`cStat`) está na lista configurável `_NFCE_ERRO_PERGUNTAR` (erros
    tipicamente de comunicação/timeout), o sistema **pergunta ao operador** `"<motivo>^ ^Deseja
    enviar novamente?"` — se sim, reenvia sem cancelar (`caixa_lib.prg:39662-39672`); senão, segue
    para cancelamento.
  - Loga o evento em `LogCupom` (condicionado à régua `_NFE_CUPOM_REJ`) e mostra `MyAlert` com o
    motivo (`caixa_lib.prg:39676-39679`).
  - Ao sair deste bloco com `lvalidou := .f.`, o cancelamento automático descrito na seção
    [Emissão de cupom fiscal](#orquestração--emitecupomfiscal-caixa_libprg39784-40268) é acionado
    pelo chamador (`EmiteCupomFiscal`).
- **Timeout de espera** (30 tentativas × N ciclos de espera, configurado por `_NFCE_SLEEP_RETORNO`):
  a cada 30 tentativas sem resposta ainda, reseta a barra de progresso; após 4 resets (120
  tentativas totais), em **ambiente de treinamento**, oferece pular o processo manualmente
  (`'TREINAMENTO: Deseja pular este processo?'` → `'TREINAMENTO: Retornar o cupom como
  CANCELADO?'`); em produção com chamada em background (ex. via billing assíncrono), sai do loop
  sem validar (`lValidou:=.f.`) em vez de travar o processo (`caixa_lib.prg:39572-39601`).

### Contingência específica de MFE (`NFCE_ConsultaContingencia`, `caixa_ecf.prg:10818-10869`)

Consulta `ECADSAT.NFCE_ATIVO`/`NFCE_DATA_ATIVACAO` por filial+IP do equipamento MFE. Se
`NFCE_ATIVO='S'` e a data de ativação é **hoje**, considera que a filial está em **modo de
contingência NFC-e** (emite NFC-e "manual" em vez de aguardar o MFE); caso a ativação seja de um
dia anterior, **desativa automaticamente** (`UPDATE ECADSAT SET NFCE_ATIVO='N'...`) — ou seja, o
modo de contingência **expira ao fim do dia** e precisa ser reativado manualmente todo dia em que
for necessário (`caixa_ecf.prg:10837-10851`). Há um bloco equivalente comentado (código morto,
`caixa_ecf.prg:10853-10868`) que usava campos em `SPARAMTO` — **[INFERÊNCIA]** versão anterior do
mesmo mecanismo, substituída pela tabela `ECADSAT`.

### Monitor manual de notas rejeitadas (`ss_gan_nfe2.prg`)

Tela `ss_gan_nfe2()` — "ROTINA PARA TRATAMENTO DE NOTAS FISCAIS REJEITADAS"
(`ss_gan_nfe2.prg:71`) — acesso restrito por régua `_FISCALST` (`"Voce nao possui acesso !"` se não
autorizado, `ss_gan_nfe2.prg:46`). Lista as notas de `FR_NFE` com `STATUS` filtrado (rejeitadas ou
aguardando retorno) dentro de uma janela de data informada pelo operador, permitindo:

- `Envia_nfe(lCont, lEspera)` (`ss_gan_nfe2.prg:1804-1852`): reenvia manualmente a nota
  (`Gera_nfe(ENT_SAI, KEYDOC_ORI, 1)`), aguarda o retorno e mostra `"Nota fiscal <chave>
  autorizada"` ou `"Nota fiscal nao autorizada"`. Se a nota já tinha cancelamento/inutilização em
  andamento (`DTENV_CANC`/`DTENV_INUT` preenchidos), bloqueia com `"Nota fiscal cancelada no GAN -
  Nao pode ser corrigida !"` (`ss_gan_nfe2.prg:1846-1849`).
- Serve como a ferramenta operacional de **retomada manual** para os casos em que o retry
  automático (`VerificaStatusArquivo`) já desistiu ou quando o processo caixa já foi encerrado.

(Fontes: `caixa_lib.prg:39535-39712`, `caixa_ecf.prg:10818-10869`, `ss_gan_nfe2.prg:1-150,
1804-1852`.)

---

## Emissão de NFC-e/CF-e SAT — impressão local (`EmiteNFCe`/`EmiteSAT`, `caixa_ecf.prg`)

Após a aprovação (ou para reimpressão), `EmiteNFCe(pEmpresa, pFilial, pNumDoc, pSerie, ...)`
(`caixa_ecf.prg:8966-9053`) e `EmiteSAT(...)` (`caixa_ecf.prg:9058-9123`) fazem a **impressão local
do cupom** na impressora térmica não fiscal da loja:

- `EmiteNFCe`: busca o registro em `FR_NFE` (chave `"C"+emp+fil+doc+serie`); se não achar, `"NFC-e
  nao encontrada na base do GAN!"`. Busca o XML aprovado em `E_XML_NFE` pela chave de acesso
  decomposta (CNPJ/número/AAMM/modelo/série extraídos da própria chave de 44 dígitos); se não
  achar, `"Arquivo de Retorno da NFC-e nao encontrado!"`; se está marcado como efetivada mas sem
  XML persistido, orienta: `"XML do Cupom Aprovado nao encontrado no Servidor.^Se for necessario a
  reimpressao devera entrar no portal da Neogrid,^localizar o cupom e clicar em 'Reenviar ao
  ERP'^apos alguns minutos tente novamente!"` (`caixa_ecf.prg:9002-9005`). Resolve a impressora não
  fiscal configurada por IP do caixa (`peg_imp`); se não houver impressora cadastrada para a
  filial: `"Filial SEM impressora NAO FISCAL (NFC-e) "` (`caixa_ecf.prg:9028-9034`).
- `EmiteSAT`: mesmo padrão usando a tabela `FR_SAT` em vez de `E_XML_NFE`; prioriza o XML de
  **retorno** e cai para o XML de **envio** se o de retorno não existir; se nenhum existir, `"XML
  de Retorno nao encontrado!"`; sem impressora: `"Filial SEM impressora NAO FISCAL (CF-e SAT) "`.
- Ambas chamam `ImprimeNFCeSAT(...)` para o layout de impressão propriamente dito (não lido em
  profundidade — fora do núcleo de regras de negócio fiscal) e, se configurado, em seguida
  `EmiteRelatorioGerencialSAT_NFCe(...)` (relatório gerencial interno complementar ao cupom).

(Fonte: `caixa_ecf.prg:8966-9123`.)

---

## Cancelamento de nota fiscal de venda

### `Cancela_NF(pES, pKeyDoc, pImpressaFisica, pOBS_Canc, lAutomatico, lSemMsg, lGeraXML, lTrocas, nEncargos, cTipoTroca)` (`ganlib3.prg:10464` em diante)

Rotina genérica de cancelamento (entrada **ou** saída), usada tanto pelo fluxo automático de
rejeição de cupom (`EmiteCupomFiscal`, com `pOBS_Canc := "PROCESSO DE CANCELAMENTO AUTOMATICO DO
CUPOM REJEITADO"`) quanto por telas manuais (ex. `gan_1.prg:20069`). É uma função extremamente
extensa (milhares de linhas, não lida por completo dado o volume) que reverte, além do próprio
cabeçalho/itens fiscais: reserva de estoque, hexadecimais (IMEI) capturados, comissões, contas a
receber/pagar vinculadas (encargos, TEF), trocas (`FTROCAS`), vínculos de serviço, e outras
dezenas de tabelas satélites (ver lista de `SaveStatusAlias` em `ganlib3.prg:10537-10664` — mais
de 50 tabelas envolvidas). **[INFERÊNCIA]** dado o volume de efeitos colaterais, uma reescrita deve
tratar isso como um processo de "estorno" transacional amplo, não uma simples marcação de
`SCANC=.T.`; recomienda-se levantamento dedicado dessa função em uma tarefa própria antes de
implementar o cancelamento no sistema novo.

### `Gera_Nfe_Cancelamento(cNota, cJust, aNota, cTipoNota, lSemMsg, lViaNDD)` (`ganlib3.prg:25299-25394`)

Gera o XML de cancelamento (`<cancNFe>`) ou, via NDDigital, o XML unificado `<nfeCancInut>`:

- **Justificativa obrigatória**: se `cJust` estiver vazia, `"InFormar Justificativa"` e a função
  retorna vazio sem gerar XML (`ganlib3.prg:25353-25358`) — a SEFAZ exige uma justificativa de
  cancelamento com no mínimo 15 caracteres (regra de negócio da própria NFe, não replicada
  explicitamente aqui em validação de tamanho, **[INFERÊNCIA]** possivelmente validada em tela
  antes de chegar nesta função).
- O envelope XML de cancelamento usa a versão do schema `1.07` ou `2.00` dependendo da UF (`PR`) e
  da data de emissão da nota original vs. uma data de corte parametrizada (`_DTFIMNFE1.10`) —
  **[INFERÊNCIA]** ajuste de compatibilidade com uma migração de versão de schema da SEFAZ-PR
  específica (`ganlib3.prg:25372`).
- Grava a justificativa em `FR_NFE->MOTIVOCANC` (`ganlib3.prg:25387-25390`).

(Fontes: `ganlib3.prg:10464` [`Cancela_NF`, cabeçalho e alocação de tabelas], `ganlib3.prg:25299-25394`
[`Gera_Nfe_Cancelamento`].)

---

## Nota de Complemento de ICMS (`emiss_nfcompl.prg` / `emiss_nfcompl_new.prg`)

**Não é** o fluxo de "nota complementar de venda" do PDV — é uma **ferramenta de back-office** para
emitir notas fiscais avulsas do tipo **Complemento de ICMS** (`STIPDOC = "CI"`), usada pelo setor
fiscal para corrigir/complementar o recolhimento de ICMS de notas de venda já emitidas
anteriormente (ex. após auditoria ou mudança de alíquota retroativa). Fluxo:

1. Tela de menu (`emiss_nfcompl()`, `emiss_nfcompl.prg:25-70`) com 4 opções: criar estrutura de
   tabela temporária de trabalho (`cria_structure`), importar dados de um **arquivo texto** com
   layout fixo (`importa_arq` — instrui o operador a colar o arquivo em
   `/home2/prefeitura/teste/arq_nfcompl.txt`, trocar `;`→`|`, remover `.` de milhar, trocar `,`→`.`
   decimal — processo manual e propenso a erro humano), emitir as notas (`gera_nfcompl`), e
   consultar log.
2. `gera_nfcompl()` (`emiss_nfcompl.prg:145` em diante): para cada linha pendente
   (`status` vazio) na tabela temporária `tmp_nfcompl`, localiza a NF de origem
   (`busca_nfe`/`valida_nf_saida_sefaz`) e emite uma **nova nota avulsa de um único item**
   ("COMPLEMENTO DE ICMS") via a função genérica `nf_outras(...)`, com CFOP e valores de
   base/ICMS informados no arquivo importado, e texto de observação padrão: `"COMPLEMENTO DE ICMS
   REF. A NF <número> SERIE <série> EMITIDA EM <data> Valores Corretos: Base ICMS: <x> Vr. ICMS:
   <y> ..."` (`emiss_nfcompl.prg:298-300`).
3. `emiss_nfcompl_new.prg` é a mesma ferramenta, versão mais recente que aceita o nome do arquivo
   de importação como parâmetro de tela em vez de caminho fixo — **[INFERÊNCIA]** provável
   substituto direto do arquivo antigo; confirmar com o time se `emiss_nfcompl.prg` ainda está em
   uso ou é código morto mantido por compatibilidade.

**Nota para a reescrita**: como este processo é manual, em lote, de baixíssimo volume (correção
fiscal pontual) e usa uma função de emissão genérica (`nf_outras`) compartilhada com o módulo de
importação SAP (`gera_nota.prg`, ver abaixo), **não deveria ser confundido com o fluxo de emissão
de venda no PDV** ao planejar a reimplementação em Java — é candidato a ferramenta administrativa
separada, não parte do "caminho quente" (hot path) de vendas.

(Fonte: `emiss_nfcompl.prg:1-330`, `emiss_nfcompl_new.prg:1-30`.)

---

## Arquivos investigados e descartados do escopo

Conforme instruído, os arquivos abaixo foram checados rapidamente (grep de chamadas às funções
centrais de emissão) e **não fazem parte do núcleo de emissão de NF de venda no PDV/caixa** — são
documentados aqui apenas para registrar que foram investigados e por quê foram descartados:

- **`gera_nota.prg`** (3.520 linhas): apesar do nome, é um **utilitário batch de importação de
  notas de entrada/transferência/devolução vindas de arquivos-texto do SAP** (`ent_mc`, `ent_dr3`,
  `ent_trc` — Central de Compras). Usa a função genérica `NF_OUTRAS_SAP` (`gera_nota.prg:2148`)
  para gravar as notas geradas a partir do EDI, mas **não participa da venda ao consumidor**. Já
  citado no modelo de dados (`01-fiscal-saida.md`) como rotina relacionada a FRSAID/FRSCOMP, mas
  pelo lado de **entrada/central de compras**, não de emissão de venda em loja.
- **`gan_1.prg`** (95.306 linhas, "Módulo de Estoque e Preço & Custos"): único ponto de contato com
  o núcleo de emissão é uma chamada manual a `Cancela_NF("S", ...)` em uma tela de cancelamento
  (`gan_1.prg:20069`) — não gera notas, apenas cancela. Não lido em profundidade além disso.
- **`gan_2.prg`** (36.148 linhas): nenhuma chamada às funções centrais de emissão/cancelamento
  encontrada por grep; o cabeçalho do arquivo (função `Exibe_Ressarcimento`) sugere foco em telas
  de **ressarcimento de ICMS-ST**, tema tributário mas fora do fluxo de emissão em si.
- **`gan_23f.prg`** (82.747 linhas, "Módulo de Faturamento e Venda Loja"): apesar do nome sugerir
  forte relação com o tema, nenhuma chamada direta às funções centrais de emissão foi encontrada
  por grep — **[INFERÊNCIA]** provavelmente contém as **telas de composição do pedido de venda**
  (`FCARPED`/`FCARP_CP`) que antecedem a chamada a `Gera_PKNota_Cx`/`GeraNf` a partir de
  `caixa.prg`, mas não a lógica de emissão fiscal propriamente dita. Recomenda-se leitura dedicada
  em uma tarefa futura se o escopo precisar cobrir a montagem do pedido (fora do que foi pedido
  aqui: "emissão").
- **`gan_467.prg`** (62.690 linhas, "Contabilidade, Fiscal e Suprimentos"): nenhuma chamada direta
  às funções centrais de emissão encontrada por grep; já documentado em
  [01-fiscal-saida.md](../data-model/01-fiscal-saida.md) como responsável por
  **impressão/reimpressão e cancelamento de documento fiscal** (`FRSAID->SCANC`) — tema de
  pós-emissão, não da emissão em si.
- **`gan_5d.prg`** (62.339 linhas, "Módulo de Finanças e Transportadoras"): contém **uma única**
  chamada a `GeraNf(..., "VF", ...)` (`gan_5d.prg:9731`), no contexto específico de **impressão de
  garantia com nota fiscal no Financeiro/Caixa Geral** (conforme o próprio changelog do arquivo:
  "Tela para impressao de Servico de garantia no Financas/caixa geral/garantia com Nfiscal").
  Ponto de uso periférico do mesmo motor `GeraNf`, não um fluxo de emissão paralelo.

---

## Referência a cálculo de impostos (fora de escopo deste documento)

Durante a leitura das rotinas de emissão, os seguintes pontos de cálculo tributário foram
identificados mas **não detalhados aqui** — são escopo do documento de "cálculo de impostos":

- `Gera_Nfe_Itens` (`ganlib3.prg:18132`) — cálculo de ICMS, ICMS-ST, IPI, PIS, COFINS, FCP, DIFAL e
  os novos campos de IBS/CBS (Reforma Tributária) por item, na montagem do XML.
- `Gera_Nfe_Total` (`ganlib3.prg:19815`) — totalização da nota (`hNfe_Totais:IBS_CBS`, bases,
  valores).
- Blocos extensos de cálculo de ICMS-ST, DIFAL, FCP, partilha ICMS interestadual (EC 87/2015) e
  campos de transição da Reforma Tributária (`PBVF_*`, `REPB_*`, `RSAN_*`, família `FEEF`) dentro
  do próprio `GeraNf` (`ganlib1.prg`, seção de gravação de `FRSCOMP`).
- Campos de imposto por item já catalogados em
  [01-fiscal-saida.md § FRSCOMP](../data-model/01-fiscal-saida.md#frscomp).

---

## Resumo do "caminho feliz" (happy path) — venda em loja com NFC-e

Para servir de referência rápida ao time de reimplementação, o caminho sem erros para uma venda de
consumidor final em uma filial habilitada a NFC-e é:

1. Operador finaliza o pedido no caixa → `caixa.prg` chama `Gera_PKNota_Cx` (`caixa.prg:6413`).
2. `Gera_PKNota_Cx` valida cadastro (tabela/cliente/cidade), filial não bloqueada, decide o canal
   (NFC-e, pois `GetFilialNFCE(ffir)` e cliente é Pessoa Física) e que `PodeEmitirCupom` retornou
   verdadeiro (dentro do limite de valor e `DeveEmitirNFe` não força NF completa).
3. Chama `EmiteCupomFiscal` → `ImprCupon` grava o cupom (`CUPON`) → `EnviaXMLCupom("NFCE", ...)`.
4. `EnviaXMLCupom` chama `Gera_nfe("C", cNumNfe, 1)` → `Gera_Nfe` monta o XML completo
   (cabeçalho/emitente/destinatário/itens/total/transporte), grava em `FR_NFE` com `STATUS="0"` e
   envia à fila do integrador (NDDigital ou Neogrid, conforme filial).
5. `VerificaStatusArquivo` faz polling em `FR_NFE->STATUS` até receber `"1"`/`"6"` (aprovado).
6. `emiteNFCe(...)` imprime o cupom não fiscal na impressora térmica da loja.
7. `GravaNf_rec` registra o número/série da nota no romaneio de expedição; se aplicável,
   `Fil_ImprVNAutom`/`DeveEmitirNFe` decide se também imprime a 2ª via (VN) automaticamente.
8. Retorno ao caixa: venda concluída, número da NF exibido/impresso ao cliente.

Qualquer desvio desse caminho (rejeição SEFAZ, timeout, IMEI pendente, filial em contingência,
cliente PJ, valor acima do limite, produto sem pack) direciona para um dos fluxos alternativos
detalhados nas seções acima.
