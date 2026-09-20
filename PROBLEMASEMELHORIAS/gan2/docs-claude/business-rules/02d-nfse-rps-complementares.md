# Fase 2 — Regras de Negócio: NFS-e, RPS e Notas Complementares/Diversas

> Domínio: emissão fiscal de **Nota Fiscal de Serviço Eletrônica (NFS-e)**, **RPS** (Recibo Provisório de
> Serviços), **NF-e modelo 55 emitida para serviço** (cenário "DF"/Distrito Federal e filiais equivalentes),
> **cancelamento fiscal de serviço** e **vínculo contratual (FNFCONTR)** entre serviço vendido e nota emitida.
> Reconstruído por engenharia reversa do código-fonte real (`.prg`) do sistema GAN
> (xHarbour/Harbour, Oracle), sem acesso a DDL original nem à documentação funcional oficial.
>
> **Fontes usadas, em ordem de prioridade:**
> 1. Leitura direta do corpo das funções em `lib_nfse.prg`, `rpsgera.prg`, `rpsgera_tambore.prg`,
>    `manut_rps.prg`, `nfsemonitor.prg`, `bi_ajusta_fnfcontr.prg`, `lib_serv.prg`, `trocas.prg` e das
>    funções relevantes extraídas de `ganlib1.prg`–`ganlib6.prg` (bibliotecas de 60-90 mil linhas,
>    não lidas na íntegra — localizadas por `grep` de declarações de função e lidas por completo).
> 2. `docs-claude/appendix/_consolidado_analises_legadas.md` — análises técnicas anteriores,
>    tratadas como fonte primária complementar onde disponível (seções `ANALISE_LIB_NFSE.md`,
>    `MAPEAMENTO_HASH_NFE_SERVICO.md`, `MAPEAMENTO_NFSE_COMPLEMENTAR.md`).
> 3. `docs-claude/data-model/01-fiscal-saida.md` — modelo de dados já levantado para `FNFSERV`,
>    `FNFSCOMP`, `FNFCONTR`, `FR_NFE` (piloto da Fase 2).
>
> Toda regra cita `arquivo.prg:linha` ou nome de função. **[INFERÊNCIA]** marca dedução sem
> confirmação explícita no código. Mensagens de erro/alerta são citadas literalmente entre aspas.

---

## Visão geral da arquitetura

O sistema GAN emite três tipos de documento fiscal para serviços, todos usando o mesmo par de
tabelas `FNFSERV` (cabeçalho) / `FNFSCOMP` (itens), diferenciados pelo campo `FNFSERV->FTIPO_DOC`:

| `FTIPO_DOC` | Significado | Mecanismo de emissão |
|---|---|---|
| `S` | NFS-e (Nota Fiscal de Serviço Eletrônica) | XML gerado via `RpsXml()`/`RpsXml_ABRASF_201c()` (`lib_nfse.prg`) e enviado à prefeitura via integrador **Neogrid** |
| `D` | NF-e modelo 55 para serviço (cenário "DF" — filiais/UFs onde o serviço é fiscalizado como NF-e, não NFS-e) | `Gera_nfe("R", cNumNFe, nTPNFE_SAIDA)` → `Cabecalho_NFE_Servico()`/`Dados_itens_Nfe_Servico()` (`ganlib3.prg`), enviado à SEFAZ |
| `L` | Lote (gerado para envio posterior em lote) | mecanismo de arquivo texto direto à prefeitura (`rpsgera.prg`/`manut_rps.prg`), usado por municípios que não aceitam o layout Neogrid (ex.: layout próprio São Paulo/Rio de Janeiro/Barueri/Taboão da Serra) |
| `I` | Impressão (nota não eletrônica) | impressão local do RPS (`imprnfs()`), sem transmissão eletrônica |

A decisão entre `S`/`D` é feita por filial via `GetEmite_NFS_NFE(nEmp, cFilial)`, que lê
`SPARAMTO->PNFS_NFE` (parâmetro por empresa+filial). A decisão entre emitir imediatamente,
enfileirar em lote, ou não emitir, depende do tipo de serviço (`FRSERV->GSERV`) — ver seção
"Fluxo de geração" abaixo.

*Fonte: `lib_nfse.prg:1578` (`GetEmite_NFS_NFE`), `ganlib2.prg:54074` (`GeraNotaServ`, campo
`FNFSERV->FEMIT_NFE`), consolidado (`MAPEAMENTO_NFSE_COMPLEMENTAR.md`, seção "FTIPO_DOC").*

---

## Fluxo de geração de NFS-e/RPS — quando e por que uma nota de serviço é gerada

### Gatilho central: `GeraNFServ_Automatico()`

A função `GeraNFServ_Automatico()` (`caixa_lib.prg:42244`) é o ponto de entrada padrão, chamado
no momento em que um serviço é vendido/baixado (ex.: venda de garantia estendida no PDV, baixa de
Suporte Digital, geração de NIO). Ela decide **se** e **quando** a nota é emitida:

1. **Bloqueio de cortesia** (primeiro teste, sempre aplicado): se `EhServCortesia(FRSERV->GCODS, FRSERV->GVRSERV)`
   retorna verdadeiro, a função retorna imediatamente **sem gerar nota alguma**.
   `EhServCortesia()` (`ganlib3.prg:6833`) considera cortesia quando o código do serviço (2
   primeiros caracteres) está na régua `_SUPORTEDIG` (códigos de Suporte Digital, prefixo "GY")
   **e** o valor do serviço é `<= Val(Regua("_GI_VLR_EMITE_RPS"))` (histórico: valor fixo de
   R$ 0,01; hoje parametrizado — comentário do autor: *"DMND0001840 - Trava na emissao para NF de
   GYs de R$0,01"*, alterado de `nValor==0.01` para `nValor <= Val(Regua(...))` em 05/03/2025).
   **Regra**: serviços de Suporte Digital vendidos por valor simbólico (cortesia) nunca geram
   NFS-e. *Fonte: `ganlib3.prg:6833-6843`, `caixa_lib.prg:42247-42249`.*

2. **Ramo NF-e (cenário "DF")**: se `GetEmite_NFS_NFE(empresa, filial)` é verdadeiro **e** o tipo de
   serviço é Suporte Digital (`Y`) ou FastPrime (`X`), gera a nota imediatamente via
   `GeraNotaServ_Frserv(.f.)`. *Fonte: `caixa_lib.prg:42252-42255`.*

3. **Ramo NFS-e — Suporte Digital (`Y`) ou FastPrime (`X`)**:
   - Se a filial de emissão (`FRSERV->GFIL_NFSRV`) está habilitada para NFS-e eletrônica
     (`FilNFSe("F", filial)`) **e** já passou a data de corte de RPS eletrônico da filial
     (`DataRPS(empresa,filial)` não vazio), emite imediatamente via `GeraNotaServ_Frserv(.f.)`.
   - Caso contrário (filial ainda **não** habilitada para NFS-e eletrônica), **não emite agora**:
     chama `GeraDadosRPS("I", certificado)`, que insere um registro em `FCONTRPS` para emissão
     posterior em lote — mas **somente se** o valor do serviço for maior que
     `Val(Regua("_GI_VLR_EMITE_RPS"))` **e** o certificado começar com `"GY"` (`ganlib2.prg:54452`).
     Essa fila (`FCONTRPS`) é processada depois pelos jobs batch `rpsgera.prg`/`manut_rps.prg`
     (ver seção "Geração de RPS em lote").
   *Fonte: `caixa_lib.prg:42257-42269`, `ganlib2.prg:54398-54469` (`GeraDadosRPS`).*

4. **Ramo NFS-e — NIO (`N`, Nota de Instalação e Orçamento)**: se o serviço não está com
   agendamento pendente (`!FRSERV->GNIOAGENDA`) e já passou a data de corte da filial
   (`DataRPS(...)` preenchido), emite imediatamente via `GeraNotaServ_Frserv(.f.)`.
   *Fonte: `caixa_lib.prg:42270-42274`.*

5. **Demais tipos de serviço** (`G`=Garantia estendida, `S`=Seguro, `H`=Habilitação, `M`=Market
   Place, e NIO ainda com agendamento pendente) **não são cobertos por `GeraNFServ_Automatico()`**
   — a emissão desses tipos é manual/via fiscal (confirmado pela tabela "Tipos de Serviço NFSe" do
   consolidado — ver seção seguinte) ou disparada por outro fluxo, como o cenário "DF" descrito
   abaixo. **[INFERÊNCIA]** com base na ausência desses tipos nos ramos de `GeraNFServ_Automatico`.

### Cenário "DF" — nota de serviço vinculada a produto (`GeraNFServ_Automatico_Bonsai`)

Quando o serviço é vendido **junto com um produto** em uma NF de saída (FRSAID), existe um fluxo
específico batch, `GeraNFServ_Automatico_Bonsai()` (`gan_467.prg:53664`), que itera uma lista
temporária de pendências (`tmp->processar`) contendo o par NF de produto + serviço vinculado, e
chama `GeraNotaServ_Frserv(.t.)` para cada item pendente. Mensagens de erro literais:
- *"Nao encontrei servicos vinculados a nota ou cliente informado.^^Caso haja algum servico,
  verifique se o mesmo consta como pago^^ou se existir RPS anterior verifique se a mesma esta
  cancelada."* (quando a filial já emite eletronicamente)
- *"Nao encontrei servicos vinculados a nota ou cliente informado.^^Caso haja algum servico,
  verifique se o mesmo^^consta como pago ou nao tenha NF de servico emitida."* (quando ainda não
  emite eletronicamente)
- *"Problema ao processar a NF [filial].[número].[série]. Verifique."*

*Fonte: `gan_467.prg:53664-53704`.* O consolidado confirma esse relacionamento: quando a venda
inclui serviço com produto, os dados de `FRSAID` são copiados para o cabeçalho `FNFSERV` via
`Posiciona_dados_NF_Saida()` (referenciada, não localizada dentro do escopo lido —
**[INFERÊNCIA — não confirmada em `ganlib1-6.prg` dentro do escopo desta leitura]**).

### Núcleo de criação do registro fiscal: `GeraNotaServ()`

`GeraNotaServ(pEmpe, pFili, pTipServ, pSubTipo, pCpg, pFor, pItens, pValorServ, ...)`
(`ganlib2.prg:53845`) é a função que efetivamente cria os registros em `FNFSERV`/`FNFSCOMP`
(chamada por `GeraNotaServ_Frserv()`, que monta os parâmetros a partir de `FRSERV`). Passo a
passo:

1. **Mapeia o tipo de serviço para o tipo de documento fiscal** (`FTIPDOC`/`ECADMOV`):
   `I`/`B`→`WI` (instalação), `N`→`PN` (NIO), `Y`→`PY` (Suporte Digital), `P`→`PW` (entrega
   programada), `K`→`PS` (venda POSA/cartão), `M`→`PS` (retenção IR — PCR REINF), `G`/`E`/`H`
   (garantia/seguro/habilitação) →`PS` **somente se `!lgeratcrec`**, `X`→`PX` (FastPrime),
   `A`/`C`→`PS` também condicionado a `!lgeratcrec`. Se nenhum mapeamento casa,
   `cTipDoc:=" "` (vazio) e a função falha adiante com o erro *"Tipo de Documento '[tipo]' nao
   definido!"*. *Fonte: `ganlib2.prg:53870-53891`.*
2. **Valida cadastros obrigatórios**: se o tipo de documento (`ECADMOV`) ou a condição de
   pagamento (`TCPG_VEN`) não existem, aborta com os alertas literais *"Nao encontrei o cadastro
   do tipo de movimento"* / *"Nao encontrei o cadastro da condicao de pagamento"*.
   *Fonte: `ganlib2.prg:53935-53943`.*
3. Só prossegue se `pValorServ>0` (valor do serviço maior que zero) — reforça a regra de não gerar
   nota para valor zero/cortesia. *Fonte: `ganlib2.prg:53944`.*
4. **Numeração**: `nNFServ := PegaID("NFSERVICO", filial, "", empresa)` — gerador de sequência
   dedicado por filial. Série obtida por `GetSerie_NFS(empresa, filial)`.
5. Grava o cabeçalho `FNFSERV` com `FSTATUS := "1"` (estado inicial), CFOP via
   `fn_CFOP_NotaServico()`, alíquotas de ISS/PIS/COFINS calculadas (ver seção "Cálculo de ISS"),
   e as 4 linhas de observação livre (`FDET1..FDET4`).
6. Para cada item em `pItens`, grava `FNFSCOMP` com valor, quantidade, base de cálculo, ISS,
   PIS, COFINS do item (deduzindo o ISS retido quando aplicável).
7. Define `FNFSERV->FEMIT_NFE := GetEmite_NFS_NFE(empresa,filial)` — só neste ponto a nota
   "decide" definitivamente se será tratada como NF-e ou NFS-e (o valor pode ter mudado desde a
   preparação inicial da chamada).
8. **Contabilização prévia**: `CONTAB_PRE(...)` grava o lançamento contábil da venda do serviço
   de imediato (histórico `"NFS_"+número`), independente do resultado da emissão fiscal.
9. Se a condição de pagamento gera título a receber (`ECADMOV->TC_CPG`) e não é tipo `K`
   (POSA) com `lgeratcrec=.f.`, gera o título via `geratcrec()` e credita `SCADGER->RCREDUS`
   (saldo de crédito do cliente).
10. **Roteamento de emissão** (excludente):
    - Se `FNFSERV->FEMIT_NFE`: emite NF-e modelo 55 via `Gera_nfe("R", chave, nTPNFE_SAIDA)`.
    - Senão, se a filial tem corte de RPS configurado (`DataRPS`) **e** está habilitada para
      NFS-e eletrônica (`FilNFSe`): gera o XML via `RpsXml()`/`RpsXml_ABRASF_201c()` (layout
      conforme o município, ver seção "Diferença entre municípios").
    - Senão, se a filial tem corte de RPS mas **não** está habilitada eletronicamente: ou
      imprime localmente (`imprnfs`, se a filial está na régua `_RPSIMPRESSOGAN`) ou gera o
      arquivo texto de lote (`RPSGeraArquivo`, mecanismo legado por prefeitura).
    - Senão (nota "convencional", sem RPS): contabiliza imediatamente
      (`contabiliza("V", chave)`) e imprime (`imprnfs`).
11. Mensagens de sucesso/erro literais devolvidas ao usuário (variam conforme o ramo):
    *"NF-e [chave] gerada com sucesso."* / *"Nao foi possivel gerar o NF-e."*;
    *"RPS [chave] gerado com sucesso."* / *"Nao foi possivel gerar o RPS."*;
    *"Nota Fiscal [chave] gerada com sucesso."* / *"Nao foi possivel gerar a NOTA FISCAL."*

*Fonte: `ganlib2.prg:53845-54215` (função completa lida integralmente).*

### Vínculo com o certificado de serviço (`FRSERV`↔`FNFCONTR`↔`FNFSERV`)

`GeraNotaServ_Frserv()` (`ganlib2.prg:54217`) é chamada pelos gatilhos acima e é responsável por:
1. Garantir que o serviço tem uma chave (`FRSERV->GCHAVESERV`), gerando via
   `PegaID("chaveserv")` se ainda for zero.
2. **Idempotência**: verificar em `FNFCONTR` (por `NCHAVESRV`) se já existe uma nota `FNFSERV` não
   cancelada vinculada a esse certificado; se sim, **não gera nova nota** e, se `pMsg`, alerta
   *"Ja foi emitido o NF-e para este Servico!"* ou *"Ja foi emitido o RPS para este Servico!"*
   (dependendo de `FEMIT_NFE`). Essa é a regra central que impede duplicidade de nota por
   certificado de serviço. *Fonte: `ganlib2.prg:54283-54291`.*
3. Determina a **filial de emissão do RPS** por tipo de serviço: NIO/Suporte Digital/Instalação
   usam regras específicas — Instalação usa a filial do próprio serviço (`FRSERV->GFIL`), a menos
   que a tabela de venda seja "virtual" (não é `_TABELAS_LOJA`), caso em que usa um mapeamento
   de "de-para" filial-origem→filial-emissora configurado na régua `_GI_FIL_EMISS_NFSE` (formato
   `"origem|destino"`, comentário do autor: *"Neste caso, todos os pedidos gerados para a Filial
   25 deverão ter o RPS emitido na Filial 36"* — `ganlib2.prg:54308-54332`, DMND0001643,
   19/06/2024). Demais tipos usam `FRSERV->GFIL_NFSRV` (filial de NFS-e configurada no serviço).
4. Se a filial de emissão está vazia, alerta *"Nao foi informada a filial para emissao!"* e não
   gera nada.
5. Delega para `GeraNotaServ()` (seção anterior) passando cliente de faturamento — que pode ser
   diferente do cliente comprador quando `FRSERV->GCLINFSERV` está preenchido (serviço prestado
   para terceiro; ver observação de mensagem abaixo).

*Fonte: `ganlib2.prg:54217-54394`.*

**Observação de negócio (mensagem interna, não visível ao cliente):** quando
`FRSERV->GCLI <> FRSERV->GCLINFSERV`, o sistema acrescenta à descrição do RPS o texto
*". SERVICO PRESTADO PARA O CLIENTE [código] [nome]"* — cenário em que a nota fiscal do serviço é
emitida em nome do prestador contratante, mas o serviço foi de fato prestado a outro cliente final.
*Fonte: `lib_nfse.prg:267-272`, `ganlib2.prg` (mesmo padrão em `RpsXml_ABRASF_201c`).*

---

## Cálculo de ISS

### Fontes de alíquota — três mecanismos concorrentes **[ATENÇÃO — validar com fiscal antes de codificar]**

O código contém **três caminhos distintos** para obter a alíquota de ISS, com comportamentos de
fallback diferentes entre si. Isso é um risco de inconsistência que precisa ser resolvido/unificado
antes da reescrita:

1. **`pegaISS(filial, tipoServ, @cItemLista, destino, cliente)`** (`ganlib2.prg:53549`) — usado por
   `GeraNotaServ()`. Se o tipo de serviço está na régua `_ISS_IRR_RET` (lista de tipos com retenção
   possível), OU se a data atual é posterior ao parâmetro `_DT_NEW_ALIQISS` (data de corte de
   migração para a nova tabela de alíquotas), delega para `IdAliqISS()`. Caso contrário usa o
   **campo legado `SCADCID->DAL_ISS`** (alíquota fixa por cidade, sem diferenciação por tipo de
   serviço).
2. **`IdAliqISS(tipoServ, filial, @cItemLista)`** (`ganlib4.prg:15895`) — consulta a tabela
   `ALIQ_ISS` por código IBGE do município da filial + código do serviço. **Se não encontrar,
   retorna silenciosamente 5% (`nReturn := 5 // "Aliquota padrao no GAN"`)** sem alertar o usuário
   — comentário do próprio autor confirma que é um valor "padrão" hardcoded, não um erro sinalizado.
   *Fonte: `ganlib4.prg:15895-15951`.*
3. **`fValCadAliqIss(codIBGE, tipoServ, @aRetorno, lPermite)`** (`lib_nfse.prg:998`) — usado pelo
   fluxo de geração de XML NFS-e (`RpsXml`/`RpsXml_ABRASF_201c`/`HashDadosIBSCBS`). Também consulta
   `ALIQ_ISS`, mas amplia o SELECT para trazer também os campos da Reforma Tributária (IBS/CBS —
   ver seção dedicada) e, se não encontrar, **alerta explicitamente**: em modo background, grava
   log (`LogTXT(..., "nfse_auto")`); em modo interativo, exibe
   *"Faltam parametros para geracao de NFS na Tabela de Aliquotas de ISS"* — e só permite prosseguir
   se o parâmetro `lPermite` for `.T.`. *Fonte: `lib_nfse.prg:998-1037`.*

**Risco identificado**: o valor final de ISS aplicado a uma nota pode divergir conforme o caminho
de código percorrido (cadastro de cidade legado vs. tabela `ALIQ_ISS` vs. fallback silencioso de
5%). Recomenda-se, na reescrita, **unificar em uma única fonte de verdade** (a tabela `ALIQ_ISS`
por município IBGE + código de serviço) e eliminar os fallbacks silenciosos, substituindo-os por
erro explícito de configuração ausente.

### Base de cálculo

- Base padrão: `valor unitário × quantidade` do item (`NUNIT * NQTE`), por item de `FNFSCOMP`.
  *Fonte: `ganlib2.prg:54035`, `MAPEAMENTO_HASH_NFE_SERVICO.md:7792` (grupo `U` do XML NF-e).*
- **Dedução de base (layout ABRASF 2.01c apenas)**: `nfseCalcVlrDeducISS(empresa, filial, tipoServ,
  baseCalc, @obsDeducao)` (`lib_nfse.prg:3582`) consulta `ALIQ_ISS.DEDUC_ISS`/`OBS_DEDUC` por
  município+serviço e, se houver percentual de dedução cadastrado, reduz a base:
  `base_efetiva = base - (base × DEDUC_ISS/100)`. O valor deduzido e a observação são gravados por
  item em `FNFSCOMP->NVRDED_ISS`/`NOBSDEDISS`. **Esse mecanismo só existe no layout ABRASF 2.01c**
  (municípios com `NFSE_OUTRAS_ESPEC_MUNICIPIO.VERSAO_ABRASF='2.01'`) — no layout padrão antigo não
  há dedução de base por item. *Fonte: `lib_nfse.prg:3582-3614`, `ganlib2.prg:54037-54047`.*
- **Exclusão do ISS da base de PIS/COFINS**: condicionada ao parâmetro `_EXCLUSAOISSNFSERV="ATIVO"`.
  Se ativo, `CalcBasePIS(valorVenda, valorISS)` e `CalcBaseCofins(valorVenda, valorISS)`
  (`ganlib4.prg:6684-6698`) subtraem o ISS do valor antes de calcular a base de PIS/COFINS; se
  inativo, a base é o valor cheio (comentário do autor referencia RFS 35930, 31/08/2017).

### Retenção de ISS na fonte

Dois critérios distintos e não totalmente unificados controlam a retenção:

1. **Por tipo de serviço + tabela `ISS_RETIDO`**: `PesqAliqISS(filial, tipoServ, cliente)`
   (`ganlib2.prg:3206`) só é avaliado se o tipo de serviço está na régua `_ISS_IRR_RET`. Regras:
   - **Pessoa física nunca tem ISS retido** — `if scadger->rpessoa = "F" Return .f.` logo no
     início. *Fonte: `ganlib2.prg:3231-3234`.*
   - Consulta a tabela `ISS_RETIDO` por `TIPO_SERVICO + IBGE_ORIG (filial) + IBGE_DEST (cliente) +
     COD_CLI_FORN`; se não achar registro específico do cliente, tenta de novo com
     `COD_CLI_FORN` em branco (regra "genérica" por combinação origem/destino/tipo de serviço).
     *Fonte: `ganlib2.prg:3258-3275`.*
   - Quando confirma retenção: `FNFSERV->FISSRET := aliq × valor`, `FALIQISSRT := aliq×100`, e
     **zera** `FISS`/`FVRISS` (o ISS "normal" é deslocado para o bucket de retido).
     *Fonte: `ganlib2.prg:53979-53984`, `54095-54100`.*
2. **Layout ABRASF 2.01c — regra adicional por município**: no XML gerado por
   `RpsXml_ABRASF_201c`, se o tomador é Pessoa Jurídica **e** está no **mesmo** município do
   prestador (`lCodMunTomador`), usa o indicador de retenção calculado acima; senão (PF, ou PJ em
   município diferente), **força "não retido" (`"2"`)** independente do cadastro.
   *Fonte: `lib_nfse.prg:2430-2438` (`aVlr[6]`).*
3. **Exceção Pinhais (IBGE 4119152)**: campo `<oper>` do XML (indicador de operação) é invertido
   especificamente para esse município — se há retenção, envia `"2"`; senão, `"1"` (o oposto do
   padrão nacional). Comentário do autor: *"codigo ibge do prestador se for 4119152 eh Pinhais"*
   (RFS29806, Panegassi, 07/06/2017). **[VALIDAR COM FISCAL]** — regra específica de layout
   municipal, alto risco de erro se replicada incorretamente. *Fonte: `lib_nfse.prg:571-579,
   2780-2788`.*

### Retenção de IRRF (Imposto de Renda Retido na Fonte)

`PegaIRR(tipoServ, cliente)` (não localizada dentro do escopo lido diretamente —
**[INFERÊNCIA quanto à localização exata]**, referenciada em `ganlib2.prg:53919,54093,54475` e
`lib_nfse.prg:321`) retorna a alíquota de IRRF aplicável. Quando `FNFSERV->FALIQIRR > 0`:
- O valor retido é `FIRRF := aliquota × (valor/100)`.
- É acrescentado texto à descrição do RPS: *"RETENCAO DE IR [aliquota] VALOR DO IRRF: R$
  [valor]"* — contexto de negócio: PCR REINF (obrigação acessória de retenções, RFS36345, Ademir
  Pereira, 03/05/2018). *Fonte: `lib_nfse.prg:282-285`, `ganlib2.prg:53977-53978`.*

### PIS/COFINS sobre serviço

Alíquotas obtidas por funções globais `aconfins()` e `apis("",1)` (não localizadas dentro do
escopo lido — **[INFERÊNCIA quanto à localização exata]**, referenciadas em
`ganlib2.prg:53921-53922`; exemplo prático do consolidado mostra PIS=1,65% e COFINS=7,60%,
condizente com o regime não-cumulativo padrão). Base de cálculo sujeita à exclusão do ISS
conforme regra `_EXCLUSAOISSNFSERV` descrita acima. Regra de corte histórica adicional (visível
apenas no XML de NF-e modelo 55, não no XML de NFS-e): antes da data do parâmetro
`_DTCORTERFS35930`, a base de PIS/COFINS usa o valor bruto recalculado; depois, usa diretamente
`FNFSERV->FBC_PIS`/`FBC_COF` já gravados. *Fonte:
`_consolidado_analises_legadas.md:7817-7842` (`MAPEAMENTO_HASH_NFE_SERVICO.md`).*

---

## Diferença entre municípios — o sistema atende múltiplos municípios com layouts diferentes

**Sim.** O sistema GAN convive com pelo menos **dois grandes grupos de mecanismos de emissão de
NFS-e**, e dentro de cada grupo há tratamento específico por cidade:

### Grupo 1 — Integração eletrônica via Neogrid (mecanismo atual, `lib_nfse.prg`)

Duas variantes de layout XML coexistem, escolhidas por `nfseLayoutABRASF201c(empresa, filial)`
(`lib_nfse.prg:3545`), que consulta `NFSE_OUTRAS_ESPEC_MUNICIPIO.VERSAO_ABRASF` pelo código IBGE
da filial:
- **Layout "padrão"** (`RpsXml()` / `RpsGeraXml()` / `RpsGeraXmlCanc()`) — usado quando
  `VERSAO_ABRASF` não é `"2.01"`.
- **Layout ABRASF 2.01c** (`RpsXml_ABRASF_201c()` / `RpsGeraXml_ABRASF_201c()` /
  `RpsGeraXmlCanc_ABRASF_201c()`) — usado quando `VERSAO_ABRASF='2.01'`. Estruturalmente mais rico:
  inclui regime especial de tributação, incentivo fiscal, código de tributação do município
  (`CODTRIB201`), exigibilidade do ISS, dedução de base por item, tratamento de logradouro
  "de-para" (`_NFSE_LOGR_DP`), entre outros campos ausentes no layout padrão.

Regras específicas por cidade identificadas dentro desse mecanismo (todas em `lib_nfse.prg`):
- **Salvador**: série do RPS forçada para `"1"` independente do cadastro (comentário: *"Para a
  prefeitura de Salvador a serie do RPS eh diferente do constante na tabela"*), via lista de
  filiais na régua `_FIL_SALVADOR`. *Linha 608.*
- **Filiais na régua `_NFSE_SERIE_NF`**: série do RPS forçada para `"NF"` e série de prestação
  para `"99"` — *"orientacao da Neogrid"*. *Linha 610-612.*
- **Osasco (IBGE 3534401)**: telefone do tomador truncado para os últimos 8 dígitos em vez do
  padrão de 11 (*"telefone do Tomador > 9 digitos"*). *Linha 535-539, 2734-2738.*
- **Pinhais (IBGE 4119152)**: indicador `<oper>` invertido (ver seção ISS retido acima).
- **Mogi das Cruzes**: texto de observação de "valor aproximado dos tributos" usa formato mais
  compacto (sem o símbolo `%`) por limitação de 70 caracteres do campo. *Fonte:
  `lib_nfse.prg:1683-1684, 2407` (`ObsValorAproxTributos`).*
- **Filiais na régua `_NFSE_LOGR_DP`** (layout ABRASF 2.01c apenas): tipo de logradouro do
  tomador é resolvido por tabela de "de-para" (`SFDepara()`) em vez do cadastro direto — RFS36988,
  Panegassi, dez/2019. *Linha 2334-2342.*
- **Cálculo de alíquota por cidade do cliente vs. cidade da filial (Reforma Tributária)**: a
  função `CidadeParaCalculoAliqServ()` decide, por parâmetro `_NFSE_CALC_ALIQ_CLI="SIM"`, se a
  alíquota (para fins de IBS/CBS) é calculada pela cidade do **cliente** ou pela cidade da
  **filial prestadora** — comentário: *"Reforma tributaria NFSe - Mateus C. - 05/02/26"*.
  *Fonte: `lib_nfse.prg:3641-3646`.*
- **Verificação de divergência de cidade cadastrada (`ComparaCidades`)**: quando o código de
  cidade IBGE do cliente PJ difere do da filial mas o nome da cidade e a UF são iguais (indício de
  cadastro legado com código de cidade errado), o sistema exibe uma tela de confirmação e, se
  confirmado pelo operador, **corrige automaticamente** `SCADGER->RCID` do cliente, gravando log
  via `GeraLogGAN()`. *Fonte: `lib_nfse.prg:2027-2130`.*

### Grupo 2 — Arquivo texto direto à prefeitura (mecanismo legado, `rpsgera.prg`/`manut_rps.prg`)

Para municípios que não usam o padrão Neogrid, existe um layout de arquivo posicional (largura
fixa) transmitido diretamente ao portal da prefeitura, com **um formato de campo inteiramente
diferente por cidade**, selecionado pela variável `cFilialArq` (nome da cidade da filial em
maiúsculas), com ramos explícitos para: **SÃO PAULO**, **RIO DE JANEIRO**, **BARUERI**,
**TABOÃO DA SERRA**, **VOTORANTIM**. Diferenças observadas entre as cidades:
- Código de serviço municipal (`SELCODSERV`) é uma tabela de-para hardcoded distinta por cidade
  (ex.: Barueri usa códigos `'010701217'`/`'140601213'`/`'100503216'`; Rio de Janeiro usa
  `'0107'`/`'1406'`/`'1002'` combinados com `CODSERVMUN` de 6 dígitos). *Fonte:
  `rpsgera.prg:936-1000`.*
- Formato do campo "Tipo de registro" (numérico vs. caractere) muda para Rio de Janeiro
  (`hReg1["TIPOREG"] := 10` vs. `'1'` nas demais). *Fonte: `rpsgera.prg:530-534`.*
- Regra de **não enviar cancelamentos de RPS** é exclusiva de Barueri.
  *Fonte: `rpsgera.prg:789-795, 806-812`.*
- Regra de **não reenviar RPS já enviadas** (status `2/4/7/8`) é condicionada por cidade e por
  parâmetro `_RPSBARUERIREGERAR`. Para **Votorantim** há uma exceção que mostra RPS canceladas
  com status `4` mesmo com essa trava ativa (*"Ira mostrar os cancelados enviados para
  Votorantim"*). *Fonte: `manut_rps.prg:232`.*
- Importação de retorno (`NFEImportaSaoPaulo`/`NFEImportaBarueri`/`NFEImportaRJ`/
  `NFEImportaTaboao`/`NFEImportaVotorantim`) tem parsers de arquivo de largura fixa **totalmente
  distintos** por município — cada um com suas próprias colunas/offsets e sua própria função de
  validação de cabeçalho/rodapé/checksum de totais (`NFEValidaImportaSaoPaulo`,
  `NFEValidaImportaB`, `NFEValidaImportaRJ`, `NFEValidaImportaTaboao`). Mensagens de erro
  literais de validação (comuns aos parsers): *"Nao foi possivel abrir o arquivo informado !"*,
  *"Arquivo informado esta vazio ou corrompido!"*, *"Nao existe cabecalho no arquivo informado
  !"*, *"Nao existe rodape no arquivo informado !"*, *"Quantidade de linhas detalhe diferente do
  informado no rodape !"*, *"Valor da soma dos servicos no detalhe diferente do informado no
  rodape !"* (e variantes para dedução/ISS/crédito). *Fonte: `manut_rps.prg:521-767`.*

**Observação importante**: `rpsgera_tambore.prg` — apesar de estar na lista de arquivos do
escopo — está **desativado**. A função `rpsgera_tambore()` executa apenas
`MyAlert("Rotina desativada. Esta com o codigo desatualizado, utilize o GAN1!")` e retorna; todo o
resto do arquivo (incluindo a função `rpsestor()`, que zeraria um lote gerado) está dentro de um
bloco de comentário `/* ... */` que cobre da linha 50 até o final do arquivo (linha ~1780).
Comentário do autor: *"Bruno Pereira - 13/07/2017 - Codigo duplicado, removido por seguranca pois
nao esta sendo mais utilizado pelo fiscal."* **Não deve ser portado para o novo sistema** — é
código morto confirmado, mantido apenas por precaução histórica.
*Fonte: `rpsgera_tambore.prg:44-49` (guarda ativa) e `:50-1780` (bloco comentado).*

### Rollout por filial (não é "big bang")

A adoção de cada mecanismo (RPS impresso → RPS lote-texto → NFS-e eletrônica Neogrid → NF-e modelo
55) é controlada por filial via a tabela `SPARAMTO`:
- `PDTRPS` — data a partir da qual a filial emite RPS (lida por `DataRPS()`, `ganlib2.prg:81660`;
  se vazia, a filial ainda opera em modo "nota convencional" sem RPS).
- `PNFS_NFE` — indica se a filial emite NF-e modelo 55 (`GetEmite_NFS_NFE`) em vez de NFS-e.
- `PSERIE_RPS` — série específica de RPS por filial (default calculado por `GetSerie_NFS()`:
  `"A1"` se não emite RPS nem NF-e, `"A3"` se emite NF-e, `"A2"` se emite RPS/NFS-e "comum").

Isso confirma que a adoção de NFS-e eletrônica no GAN foi **gradual, filial por filial**, e o
código precisa continuar suportando (ou a reescrita precisa decidir conscientemente desativar) os
modos legados enquanto todas as filiais não estiverem 100% no fluxo eletrônico mais novo.
*Fonte: `lib_nfse.prg:1516-1598`, `ganlib2.prg:81660-81699`.*

---

## Monitoramento e reprocessamento de NFS-e pendente/rejeitada

### Tela de monitoramento (`nfsemonitor.prg`)

`Monitor_NfeServ()` (`nfsemonitor.prg:94`) é a tela operacional de consulta e ação sobre notas de
serviço. Filtros disponíveis: empresa, filial, cliente, período de emissão, faixa de RPS, faixa de
NF, série, e **status** com os seguintes valores (`aStatus`): `0-Nenhum`, `1-Cancel.`,
`2-Autorizadas`, `3-Retornos`, `4-Env.`, `5-Inutil.`, `6-Contingencia`.

A função `StatusNFs(cSituacao)` (`nfsemonitor.prg:941`) resolve o status exibido combinando dois
sub-sistemas conforme o tipo de nota:
- Para **NF-e de serviço** (`FNFSERV->FEMIT_NFE`): consulta `FR_NFE` (tabela de controle de
  eventos NFe, compartilhada com o domínio de venda de produto) e mapeia
  `FR_NFE->STATUS`: `"1"`→Inutilizada seletiva quando cancelada, `"5"`→Inutilizada,
  `"6"`→Contingência, senão Enviada/Retorno conforme presença de situação/cancelamento.
- Para **NFS-e** (fluxo Neogrid): usa diretamente `FNFSERV->FNFE_CANC`, `FNFSERV->FNFE`,
  `FNFSERV->FDTENV` — sem depender de `FR_NFE`.

`StatusNfe(cStatus)` (`nfsemonitor.prg:1003`) é a tabela de tradução textual do status de
**NF-e** (não confundir com o status de NFS-e): `0-Aguardando Ret.`, `1-Autorizada`,
`2-Rejeitada`, `3-Denegada`, `4-Cancelada`, `5-Inutilizada`, `6-Contingencia`.

### Reprocessamento de notas represadas (`gera_xml_represados`)

`gera_xml_represados(lProcTodos)` (`lib_nfse.prg:1777`) é a rotina de reprocessamento em massa
para o período de "freeze" fiscal (ver `ValidaDataCorteNFServ` abaixo). Fluxo:
1. Seleciona filiais habilitadas (`GetEmite_NFS_NFE` ou `FilNFSe`).
2. Para cada `FNFSERV` com `ENVIADO=.F.` no período represado (ou todos, se `lProcTodos`):
   - **Regra de corte histórico**: se `FNFDT <= 20/11/2013`, apenas marca `ENVIADO := .T.` sem
     gerar XML (nota antiga anterior à implantação do fluxo eletrônico — não deve mais ser
     transmitida). *Fonte: `lib_nfse.prg:1842-1858`.*
   - Caso contrário, **atualiza a data/hora do RPS para "agora"** (`FNFDT := Date()`,
     `FHORARPS := Time()`) antes de gerar o XML — ou seja, a nota represada é re-datada no momento
     do reprocessamento, não mantém a data original de venda. Isso é logado via
     `LogTXT(..., "gera_xml_repr")`. *Fonte: `lib_nfse.prg:1904-1916`.*
   - Gera o XML (RPS/NFS-e ou NF-e conforme `FEMIT_NFE`).
3. Ao final, desativa a flag de bloqueio `_BLOQ_CORTE_NFSE` na tabela `GANREGUA`.

### Período de "freeze" (bloqueio de corte)

`ValidaDataCorteNFServ(empresa, filial)` (`lib_nfse.prg:1716`) bloqueia a emissão de NFS-e/NF-e de
serviço durante uma janela de dias no fim do mês, calculada como
`EoM(Date()) - Val(Regua('_NUMDIAS_CORTE_NFSE'))`. Quando o sistema entra nessa janela pela
primeira vez, grava a flag `_BLOQ_CORTE_NFSE` (data) na tabela `GANREGUA` — as notas que
tentarem ser emitidas nesse período ficam represadas para reprocessamento posterior (seção
anterior) assim que o bloqueio for liberado manualmente (esvaziando o valor da régua) ou pelo
job `gera_xml_represados`. *Fonte: `lib_nfse.prg:1716-1753`.*

### Reenvio manual de cancelamento/inutilização (via monitor)

`CancelarNFe_Servico(aRegCanc)` (`nfsemonitor.prg:1031`) trata o reenvio manual quando o status
`FR_NFE->STATUS` indica que uma tentativa anterior não foi concluída:
- Status `"1"` (Autorizada) sem protocolo de cancelamento recebido: pergunta
  *"Deseja reenviar cancelamento da NF de servico [rps] a Sefaz ?"* e, se confirmado, reenvia
  (`Gera_nfe("R", chave, nTPNFE_CANCELAMENTO, ...)`).
- Status `"0"/"2"/"3"` (Aguardando retorno / Rejeitada / Denegada) sem protocolo de inutilização
  recebido: pergunta *"Deseja reenviar inutilizacao da NF de servico [rps] a Sefaz ?"* e, se
  confirmado, reenvia como inutilização (não como cancelamento — a nota nunca chegou a ser
  autorizada, então o procedimento correto na NF-e é inutilizar a numeração, não cancelar).
- Qualquer outro status: bloqueia com o erro *"A NF-e de servico [rps] nao pode ser Cancelada
  !^Esta com Status [status textual]"*.
*Fonte: `nfsemonitor.prg:1031-1070`.*

### Ferramenta de correção de vínculo (`bi_ajusta_fnfcontr.prg`)

Ferramenta administrativa avulsa (não uma rotina automática recorrente) que lê uma planilha CSV
exportada do BI corporativo (caminho/arquivo configurados via régua `_BI_IMP_CAMINHO`/
`_BI_IMP_ARQUIVO`) contendo pares nota/certificado que **não deveriam mais estar vinculados** em
`FNFCONTR`, e remove esses vínculos (`RemoveFNFCONTR`, `bi_ajusta_fnfcontr.prg:269`). Validações
por coluna geram mensagens de erro específicas por linha: *"[valor] Filial Invalida"*,
*"[valor] Tabela Invalida"*, *"[valor] Certificado Invalido"*, *"[valor] NFE Invalida"*,
*"[valor] RPS Invalida"*, *"[valor] Prolabore Invalido"*. Trata-se de uma ferramenta de
**saneamento de dados pontual** (não parametrizada por regra de negócio recorrente), usada quando
o cruzamento entre o BI e o GAN identifica registros de `FNFCONTR` divergentes do que a área de
comissionamento/pró-labore de serviço (Suporte Digital) reconhece como pago.
*Fonte: `bi_ajusta_fnfcontr.prg:1-342`, arquivo lido na íntegra.*

---

## Cancelamento de NFS-e/NF-e de serviço

### Função central: `CancNotaServ()`

`CancNotaServ(pChaveSrv, pEmp, pFil, pNumDoc, pSerie, pMotivo, pMsg, pUsuario, pDtCanc,
lRetornoNFSe)` (`ganlib2.prg:60918`) é chamada em dois momentos distintos, diferenciados pelo
parâmetro `lRetornoNFSe`:

**A) Solicitação de cancelamento (`lRetornoNFSe=.f.`, valor padrão)** — dispara o pedido:
- Localiza a nota por chave de serviço (`FNFCONTR->NCHAVESRV`) ou diretamente por
  empresa+filial+número+série.
- Se não encontrada: *"Nota Fiscal de Servico nao encontrada!"*
- Se já cancelada: *"Nota Fiscal de Servico ja' Cancelada!"*
- Se já cancelada fora do prazo: *"Nota Fiscal de Servico ja' Cancelada (Fora do Prazo)!"*
- **Ramo NF-e (`FTIPO_DOC="D"` ou `FEMIT_NFE`)**: valida prazo via `fPodeCancelarNFS_NFe()`
  (limite em **horas**, não dias — `DIAS_CANC × 24`). Se dentro do prazo: cancela (`status=1`,
  Autorizada) ou inutiliza (`status` em `{0,2,3}`) via `Gera_nfe()`. **Se fora do prazo**: para
  tipos de documento `PY` (Suporte Digital) ou `WI` (Instalação), marca `FCANCFORAP := .t.` **e**
  `FCANCEL := .t.` mesmo assim, e reverte a contabilização — ou seja, o cancelamento é aplicado
  internamente no GAN mesmo que o prazo legal de cancelamento perante a SEFAZ já tenha vencido
  (a nota fica "cancelada no GAN, mas potencialmente ainda ativa/pendente perante o órgão fiscal" —
  ver observação de compliance abaixo). *Fonte: `ganlib2.prg:61018-61130`.*
- **Ramo NFS-e** (demais `FTIPO_DOC`): valida prazo por `fPodeCancelarNFS()`, que delega a
  `fValDiasParaCancNFS()` (ver regra de prazo abaixo). Se dentro do prazo e a nota já tem número
  de NFS-e retornado pela prefeitura (`FNFE>0` ou `NFSEORIG` preenchido), gera XML de cancelamento
  imediatamente (`RpsGeraXmlCanc`/`RpsGeraXmlCanc_ABRASF_201c`, conforme layout do município).
  Senão, apenas marca `FDTREQC := Date()` e muda `FSTATUS` (`"2"→"6"`, senão `→"3"`) — o
  cancelamento efetivo do RPS que ainda não teve retorno de NFS-e fica pendente até o retorno
  chegar (mecanismo de "requisição de cancelamento" assíncrona).
  - Exceção: NIO (`GSERV="N"`) sem RPS eletrônico ainda ativo não pode ser cancelado
    automaticamente antes da data de corte da filial: *"Nao permitido cancelar no automatico NIO
    antes de [data]!"*
  - Sucesso interativo exibe *" CANCELADA COM SUCESSO !!!"*.

**B) Confirmação de cancelamento (`lRetornoNFSe=.t.`)** — aplicada **depois** que a prefeitura/
SEFAZ já confirmou o cancelamento (chamada pelo processamento de retorno):
- Marca definitivamente `FNFSERV->FCANCEL := .t.`, `FSTATUS := "7"` (Cancelado), grava usuário,
  data e motivo.
- Propaga o cancelamento para todos os registros de `FNFCONTR` vinculados (`NSTATUS := "C"`).
- **Estorna a contabilização**: `CONTAB_PRE()` com débito/crédito invertidos em relação à geração
  original, histórico `"NFSc"+número`.
- **Baixa/estorna os títulos a receber (`TCREC`)** associados à nota, com instrução
  `"CANC.PARC.NF"` (baixa parcial) ou `"CANCELAMENTO NF."` (baixa total), até esgotar o valor
  total da nota (`nVrTotal`).
- Se o título baixado for da forma de pagamento `"LC"` (crédito/loja) e o tipo de documento
  estiver nas listas `_notadevcredito`/`_SERVICOSDEV`, atualiza a tabela de créditos disponíveis
  ao site (`atu_tsitecred()`) — ou seja, cancelar uma nota de serviço paga com crédito de loja
  **devolve esse crédito para disponibilidade no site do cliente**.
*Fonte: `ganlib2.prg:61132-61250+` (trecho final da função, contabilização de estorno).*

### Regras de cancelamento por tipo de serviço (`CancServNFServ`)

`CancServNFServ(nChaveServ, cCert, cTipoSrv, cFilCanc, cUsrCanc)` (`lib_nfse.prg:1221`) é chamada
quando o **serviço em si** é cancelado (não a nota isoladamente) e decide se a(s) nota(s) fiscal(is)
vinculada(s) devem ser canceladas automaticamente:

| Tipo (`GSERV`) | Pode cancelar automaticamente? | Comportamento |
|---|---|---|
| `Y` (Suporte Digital) | Sim | Remove do lote de RPS pendente (`GeraDadosRPS("C", cert)`) e chama `CancNotaServ()` |
| `N` (NIO) | Sim | Chama `CancNotaServ()` diretamente |
| `X` (FastPrime) | Sim, com fluxo próprio | Atualiza `FDTREQC`/`FMOTIV`/`FSTATUS` (`"2"→"6"`, senão `"3"`) e gera XML de cancelamento diretamente (não passa por `CancNotaServ`) — só se `fPodeCancelarNFS()` confirmar prazo |
| `I` (Instalação) | Somente se **exatamente 1** serviço estiver vinculado à mesma nota (`nQtdeServicos == 1`) | Se houver mais de um serviço na mesma nota, **não cancela** (a nota atende a múltiplos serviços) |
| Demais (`G`, `S`, `H`, `M`, etc.) | **Não** | Cancelamento manual apenas, via fiscal |

*Fonte: `lib_nfse.prg:1221-1399` (dupla implementação Oracle/DBF, mesma lógica de negócio em
ambos os ramos).*

### Prazo de cancelamento por município

`fValDiasParaCancNFS(dEmissao, codIBGE, codServico, lRetData)` (`lib_nfse.prg:1048`) calcula o
prazo em **dias corridos**, lido de `ALIQ_ISS.DIAS_CANC` por município+serviço:
- `DIAS_CANC = 0`: cancelamento **não permitido** para essa combinação (`.F.` direto).
- `DIAS_CANC = 99`: valor especial — prazo é o **fim do mês** de emissão (`EoM(dEmissao)`).
- Outro valor: prazo é `dEmissao + DIAS_CANC`; porém, se esse cálculo cruzar para o mês seguinte
  (`Month(dEmissao) <> Month(dLimi)`), o prazo é ajustado para o **último dia útil do mês de
  emissão** em São Paulo (`retorna_dia_util(EoM(dEmissao),, "SP", 3665)`) — regra hardcoded para
  UF "SP" independentemente do estado real do município. **[VALIDAR COM FISCAL]** — parece uma
  regra pensada originalmente só para filiais paulistas, aplicada genericamente.
*Fonte: `lib_nfse.prg:1048-1085`.*

Para NF-e de serviço (não NFS-e), o prazo é medido em **horas** desde o retorno de autorização
(`fDiffBetw2Dates(dEmissaoRet, cHoraRet) <= DIAS_CANC×24`), erro literal:
*"A emissao da NF-e foi efetuada a mais de [n]hrs.^Nao sera permitido o cancelamento!"*
*Fonte: `lib_nfse.prg:1196-1219`.*

---

## Reforma Tributária (IBS/CBS) sobre notas de serviço

O código já contém suporte à Reforma Tributária (EC 132/2023) para NFS-e, sinalizado
recorrentemente pelo identificador de demanda `DMND0001942` (FabioADL, dez/2025–fev/2026):

- `HashDadosIBSCBS()` (`lib_nfse.prg:3113`) monta um hash com CST, classificação tributária, base
  de cálculo conjunta e os três componentes (IBS Estadual, IBS Municipal, CBS), cada um com
  alíquota padrão, alíquota efetiva, % de redução, % de diferimento e valor — todos lidos
  diretamente dos campos correspondentes de `FNFSERV` (que por sua vez são gravados por
  `GravaCamposRefTribServ()`, chamada em `GeraNotaServ()` — `ganlib2.prg:54103` — não lida em
  detalhe dentro do escopo desta análise, **[INFERÊNCIA quanto ao conteúdo exato]**).
- `GeraTagsIBSCBS()` (`lib_nfse.prg:3175`) só inclui o bloco `<IBSCBS>`/`<OutrasInformacoesIBSCBS>`
  no XML **se** `hIBS_CBS:CST` não estiver vazio **e** o parâmetro `_TAG_IBS_CBS_NFSE` estiver
  ativo (`IsReguaSIM`) — ou seja, é uma feature com **liga/desliga explícito por parâmetro**,
  provavelmente para controlar o rollout por cronograma legal/por município.
- A alíquota de referência (para o campo `NBS`/`indOp`/`indFinal`) é buscada em `ALIQ_ISS` via
  join com `SCADCID`, usando `CidadeParaCalculoAliqServ()` (cidade do cliente ou da filial,
  conforme parâmetro `_NFSE_CALC_ALIQ_CLI` — ver seção "Diferença entre municípios").

**[VALIDAR COM FISCAL]** — a implementação da Reforma Tributária em NFS-e está em construção ativa
no código-fonte analisado (comentários datados de fevereiro/2026, muito próximos da data desta
análise); é altamente recomendável confirmar com a equipe fiscal qual é o estado real de produção
dessa funcionalidade antes de portá-la, pois pode estar incompleta ou sujeita a mudanças
normativas supervenientes.

*Fonte: `lib_nfse.prg:3109-3341`, comentários `DMND0001942` espalhados por `lib_nfse.prg`.*

---

## Notas complementares/contratuais — FNFCONTR

`FNFCONTR` é a tabela de vínculo entre um certificado de serviço (`FRSERV->GCHAVESERV`) e a(s)
nota(s) fiscal(is) de serviço emitidas para ele (`FNFSERV`), com cardinalidade **1 serviço → N
notas** ao longo do tempo. Casos observados que geram **mais de uma nota fiscal para o mesmo
certificado de serviço** (portanto, "notas complementares" no sentido de reemissão/vínculo
múltiplo):

1. **Reemissão após cancelamento**: quando uma nota é cancelada (`FNFSERV->FCANCEL=.t.`), a
   verificação de idempotência em `GeraNotaServ_Frserv()` (`ganlib2.prg:54263-54280`) só considera
   "já emitido" notas **não canceladas** — logo, uma nova nota pode ser gerada para o mesmo
   certificado após cancelamento da anterior, criando um segundo vínculo em `FNFCONTR` para a
   mesma `NCHAVESRV`. Função auxiliar `RPSCancelada(chaveServ)` (`ganlib2.prg:53594`) confirma essa
   regra: só libera nova geração *"se tiver todas canceladas"* (comentário do autor).
2. **Vínculo de nota complementar de IRRF/retenção**: quando `FALIQIRR>0`, o texto da retenção é
   anexado à descrição da nota existente (não gera nota separada) — **não** é um caso de nota
   complementar distinta, apenas enriquecimento de descrição da mesma nota.
3. **Cenário "DF" (nota vinculada a produto)**: a nota de serviço gerada a partir de
   `GeraNFServ_Automatico_Bonsai()` para serviço vendido junto com produto físico é sempre uma nota
   nova por par NF-produto/serviço processado, também controlada por `FNFCONTR`.

Não foi localizada, dentro do escopo de arquivos lido, uma rotina que gere explicitamente uma
"nota complementar de diferença de preço" (ex.: reajuste contratual de um serviço de assinatura
recorrente) além dos casos acima — **[INFERÊNCIA]**: o modelo de "1 serviço → N notas" existe
primariamente para suportar reemissão pós-cancelamento e para separar o vínculo comercial
(1 certificado de serviço) de eventos fiscais distintos ao longo do tempo, não para parcelamento
de faturamento por competência. Recomenda-se validação direta com a área fiscal/produto sobre
cenários de "nota complementar" de negócio (ex.: complemento de valor, reajuste, cobrança
adicional) que não estejam cobertos pelos fluxos acima.

**Pista adicional (não confirmada em profundidade nesta análise)**: a leitura orientada de
`trocas.prg` (ver seção dedicada abaixo) não encontrou nenhuma lógica de "nota complementar"
dentro do módulo de trocas/devoluções — e identificou, por eliminação, que essa funcionalidade
provavelmente vive em dois arquivos ainda não lidos: **`emiss_nfcompl.prg`** e
**`emiss_nfcompl_new.prg`**. Esses dois arquivos não estavam no escopo de leitura desta análise de
NFS-e/RPS (que cobriu apenas nota de *serviço*, não nota complementar de *produto*/preço) —
recomenda-se lê-los numa próxima iteração dedicada especificamente a "notas complementares" antes
de finalizar a especificação funcional desse tema para a reescrita em Java.

*Fonte: `ganlib2.prg:53594-53646, 54246-54280`, modelo de dados em
`docs-claude/data-model/01-fiscal-saida.md` (seção `FNFCONTR`), achado por eliminação em
`trocas.prg` (grep exaustivo por "complementar"/"nota complementar", zero ocorrências no arquivo).*

---

## `lib_serv.prg` — regras de negócio fiscal de NFS-e dentro da biblioteca de serviços

*(Seção compilada a partir de leitura orientada de `lib_serv.prg`, arquivo de ~28.000 linhas cujo
escopo é majoritariamente o domínio de garantia/assistência técnica, já documentado em outra
frente; aqui reportam-se apenas os trechos que tocam diretamente geração/cálculo fiscal de NFS-e.
Toda a lógica fiscal do arquivo está concentrada em duas funções principais —
`GI_EmiteRPS`/`GI_ITENS_RPS` (emissão automática a partir de Ordem de Serviço de instalação) e
`ISSIR_AtualizaNF`/o cadastro CRUD de `ISS_RETIDO`/`IRR_RETIDO` — mais a função de vínculo
`GI_VinculaNotaFiscalNaOs`. As telas de impressão de apólice/certificado (Garantia, Seguro,
AppleCare, FastPrime) foram varridas e não têm relação com NFS-e/RPS.)*

### Gatilho: `GI_EmiteRPS` — emissão de NFS-e/RPS ao concluir Ordem de Serviço de instalação

`GI_EmiteRPS(cCliente, nNumOS, cFilial, nPedido, cTabVenda, cCertificado)`
(`lib_serv.prg:9000-9391`) é chamada em um único ponto do arquivo, dentro da baixa de conclusão de
uma Ordem de Serviço (`lib_serv.prg:7986-7989`), **e somente para a OS principal** — uma OS
"múltipla" (secundária, `GI_OSMultipla()`, `lib_serv.prg:10337-10355`) nunca dispara emissão
própria, pois assume-se que a NFS-e já foi emitida na baixa da OS principal.
**[INFERÊNCIA — risco]**: não há tratamento visível para o caso em que a OS principal falha mas a
secundária é concluída com sucesso.

O tipo de serviço tratado por esta rotina é sempre `cTipoSrv := "I"` (Instalação), com tipo de
documento fiscal hardcoded `c5 := "WI"` (valor anterior comentado no código era `"PS"`, trocado por
correção de defeito — mathetl/murozaki/saquino, jun/2017, motivo exato não documentado no código).

O cliente tomador da nota é `gclinfserv` (cliente pagador/PJ) quando preenchido, senão `gcli`
(cliente comprador) — mesma regra já descrita para `GeraNotaServ_Frserv()`, confirmada aqui de
forma independente.

### Regras de não-emissão (bloqueios) em `GI_EmiteRPS`

| # | Condição | Efeito | Fonte |
|---|---|---|---|
| 1 | Serviço não confirmado como pago (`FRSERV->GLANCCX` falso — "Vigente/Não Pago") | Não emite; grava ocorrência e alerta *"Nao foi possivel gerar a Nota Fiscal de Servicos^em virtude do servico encontrar-se como Vigente/NAO PAGO."*; texto de ocorrência: *"O.S. Nr. [n] NAO TEVE O RPS/NOTA FISCAL DE SERV. GERADOS"* / *"SERVICO ENCONTRA-SE COM O STATUS VIGENTE/NAO PAGO"* / *"APOS PAGAMENTO O RPS/NOTA FISCAL DE SERVICO DEVE SER GERADO MANUALMENTE"* — a reemissão pós-pagamento **é manual**, sem gatilho automático de retomada | `lib_serv.prg:9045-9071` |
| 2 | Já existe RPS/nota emitido para a chave do serviço (`FNFCONTR` por `GCHAVESERV`) | Não emite; ocorrência cita o RPS já existente: *"SERVICO JA' POSSUI RPS/NOTA FISCAL DE SERVICOS GERADO ANTERIORMENTE"* | `lib_serv.prg:9053-9081` |
| 3 | Filial na régua `_GI_FIL_NAORPS` | Nunca emite RPS para essa filial; ocorrência: *"EM CASO DE DUVIDA ENTRAR EM CONTATO COM A AREA FISCAL (1)"* | `lib_serv.prg:9111-9120` |
| 4 | Filial na régua `_GI_FIL_RPSLOTE` | Não emite agora — grava pendência em `FCONTRPS` (`FEMIT:=.F.`) para geração em lote posterior (fluxo "GAN 1 → FISCAL → Registro de Saídas → Incluir NF. Manual Serviços → S → Suporte Digital/Lote GI", `gan_467.prg:43669`); ocorrência: *"REGISTRO ADICIONADO PARA A GERACAO EM LOTE"* / *"EM CASO DE DUVIDA ENTRAR EM CONTATO COM A AREA FISCAL (2)"* | `lib_serv.prg:9104-9135` |
| 5 | Valor total do RPS ≤ parâmetro `_GI_VLR_EMITE_RPS` | Não emite; ocorrência: *"POR DETERMINACAO DA AREA FISCAL, POIS TRATA-SE DE VALOR"* / *"INFERIOR A R$ [valor]"* | `lib_serv.prg:9084, 9172, 9359-9381` |
| 6 | Item já marcado `FRSERV->GRPS == "S"`, ou item de garantia estendida ("GIKM") | Excluído da composição de itens do RPS | `lib_serv.prg:9438` |
| 7 | Item GIKM vendido antes da data de corte `_RFS1975DTINI` | Não entra automaticamente no RPS (tratado por processo legado, fora deste fluxo) | `lib_serv.prg:9463, 9476, 9510, 9521` |

As mensagens de ocorrência citam explicitamente "AREA FISCAL" — confirmando que os bloqueios por
filial (itens 3 e 4 da tabela) são regras impostas pelo departamento fiscal, não limitações
técnicas. Não existe tratamento específico de "cortesia" (nota gratuita) separado do corte por
valor mínimo do item 5 — o mesmo parâmetro `_GI_VLR_EMITE_RPS` cobre tanto valor zero quanto
qualquer valor abaixo do limite configurado.

### Composição dos itens do RPS — `GI_ITENS_RPS`

`GI_ITENS_RPS(cCliente, cFilial, nPedido, cTabVenda, @nTotal, cCertificado)`
(`lib_serv.prg:9394-9543`) monta até **2 itens** por RPS:
1. O próprio certificado de instalação agendado (busca em `FRSERV`/`FRSERV_TMP`, excluindo os já
   marcados `GRPS="S"` e os que começam com `"GIKM"`).
2. Uma eventual **garantia estendida GIKM pendente do mesmo cliente**, não agendada — comentário do
   autor: *"O segundo item será a GIKM, caso exista alguma pendente para o cliente. GIKM não é
   agendado, portanto deve-se buscar sempre na tabela de pedidos. Exceto GIKM vendidos antes da
   implantação da RFS."* Só é considerada se vendida a partir da data de corte `_RFS1975DTINI`.
   Pedidos sem vínculo de venda (`nNumPed==9999999`) são buscados por cliente+certificado em vez
   de filial+pedido+tabela. Existe um caminho SQL Oracle paralelo à navegação DBF com a mesma
   condição de filtro (`INNER JOIN ecadmat ON mfab=SUBSTR(gcods,1,2) AND mcod=SUBSTR(gcods,3)`) —
   qualquer reescrita deve replicar as duas condições de forma equivalente.

### Cálculo de ISS/PIS/COFINS por item (mesma lógica de `GeraNotaServ`, replicada aqui)

```
nvrfiss     := pegaISS( cNumFilial, cTipoSrv, @cItemLista)
nAliqPis    := Val(regua("pis_default"))
nAliqCofins := Val(regua("cofins_default"))
...
nBaseCalc := (fnfscomp->NUNIT * fnfscomp->NQTE)
If !nfseLayoutABRASF201c(nfir, cNumFilial)
   fnfscomp->nvr_iss := (nBaseCalc * (nvrfiss/100))
Else
   nVlDedISS := nfseCalcVlrDeducISS(nfir, cNumFilial, cTipoSrv, nBaseCalc, @cObsDeducao)
   fnfscomp->nvr_iss := round((nBaseCalc - nVlDedISS) * (nvrfiss/100),2)
EndIf
fnfscomp->nbc_cof := CalcBaseCOFINS(nBaseCalc,fnfscomp->nvr_iss)
fnfscomp->nbc_pis := CalcBasePIS(nBaseCalc,fnfscomp->nvr_iss)
fnfscomp->nvr_pis := (fnfscomp->nbc_pis * (nAliqPis/100))
fnfscomp->nvr_cof := (fnfscomp->nbc_cof * (nAliqCofins/100))
```
*Fonte: `lib_serv.prg:9188-9219`.* Confirma, de forma independente da leitura de `ganlib2.prg`, a
mesma regra de dedução de base por município (layout ABRASF 2.01) e de exclusão do ISS da base de
PIS/COFINS (RFS 35930). Diferença notável: aqui as alíquotas de PIS/COFINS vêm de parâmetros
globais simples (`pis_default`/`cofins_default`), não recalculadas por função dedicada.

**Bifurcação de totais no cabeçalho conforme `FEMIT_NFE`** (`lib_serv.prg:9246-9264`): quando a
filial emite NF-e (DF), os totais de ISS/PIS/COFINS gravados no cabeçalho são a **soma dos itens**
já calculados; quando não, o cabeçalho **recalcula** o ISS a partir do valor total da nota
(`fvr × fiss/100`) em vez de reaproveitar a soma por item — **[INFERÊNCIA: risco de divergência]**
entre o ISS somado item a item e o ISS recalculado no cabeçalho quando há múltiplos itens com
alíquotas ou deduções diferentes.

### Retenção de ISS e IRRF na fonte

```
fnfserv->faliqirr   := PegaIRR(cTipoSrv,fnfserv->fcli)
fnfserv->firrf      := fnfserv->faliqirr*fnfserv->fvr/100
If cTipoSrv$cTpServico .and. PesqAliqISS(fnfserv->ffil,cTipoSrv,fnfserv->fcli)
   fnfserv->fvriss     := 0
   fnfserv->fiss       := 0
   fnfserv->fissret    := nvrfiss*fnfserv->fvr/100
   fnfserv->faliqissrt := nvrfiss
EndIf
```
*Fonte: `lib_serv.prg:9267-9274`.* Mesma regra central já descrita: quando o tipo de serviço está
na régua `_ISS_IRR_RET` e há regra de retenção cadastrada (`PesqAliqISS`) para a combinação
filial/tipo/cliente, o ISS deixa de ser destacado como devido pelo prestador e passa a ser retido
pelo tomador. O IRRF é sempre calculado, independente de retenção de ISS. Logo em seguida
(`lib_serv.prg:9277`) é chamada `GravaCamposRefTribServ()` — **evento legal relevante**: comentário
*"DMND0001942 - Reforma Tributaria NFS-e - FabioADL 11/12/2025"* (ver seção dedicada à Reforma
Tributária).

### Determinação da filial emitente e regra de "de-para" entre filiais

```
aFilRPS := HB_aTokens(regua("_GI_FIL_EMISS_NFSE"), "_" )
If MyAt( cTabVen, regua("_TABELAS_LOJA") ) > 0
   // Tabela de loja: usa a filial cadastrada em GANEMP para aquela tabela de venda
Else
   // Tabela virtual (e-commerce): usa a filial do pedido, exceto mapeamento "de-para"
   // configurado em _GI_FIL_EMISS_NFSE (formato "FILORIGEM|FILDESTINO")
```
*Fonte: `lib_serv.prg:9083-9101`.* Comentário do autor exemplifica o mapeamento: *"25|36 ==> Neste
caso, todos os pedidos gerados para a Filial 25 deverão ter o RPS emitido na Filial 36"* — ou seja,
existe uma tabela de redirecionamento de filial emissora de RPS independente da filial de venda,
usada tipicamente quando a filial de venda não tem inscrição municipal/habilitação de NFS-e própria.

### Recálculo manual de ISS/IRR — `ISSIR_AtualizaNF`

`ISSIR_AtualizaNF(filial, tipoServ, cliente)` (`lib_serv.prg:12436-12592`) não é chamada de nenhum
outro ponto deste arquivo (é usada por tela de manutenção manual externa). Regra central, citada
literalmente no comentário do cabeçalho da função: **"Atualiza ISS IR somente PJ e se o servico
estiver na regua"** — pessoa física é ignorada (`If scadger->rpessoa = "F" → Return(NIL)`).
Reproduz a mesma lógica de retenção/recálculo de `GeraNotaServ`, propagando aos itens de
`FNFSCOMP`, com persistência dupla (DBF + UPDATE Oracle equivalente quando a tabela já está
migrada). **Ponto de atenção para a reescrita**: no recálculo de base de PIS/COFINS por item
(`lib_serv.prg:12562-12564`), os nomes de campo e de função aparentam estar trocados —
`fnfscomp->nbc_cof` recebe o resultado de `CalcBasePIS(...)` e `fnfscomp->nbc_pis` recebe o
resultado de `CalcBaseCOFINS(...)`. Não é possível concluir, só pela leitura desta função, se é
apenas nomenclatura enganosa (cálculo correto, nomes trocados) ou um bug histórico nunca corrigido
— **recomenda-se validar com a área fiscal antes de portar**, pois afeta a base declarada de dois
tributos federais.

### Cadastro de regras de retenção — telas `ISS_Retido`/`IRR_Retido`

As tabelas `ISS_RETIDO`/`IRR_RETIDO` (consultadas por `PesqAliqISS`/`PegaIRR`) têm manutenção via
telas CRUD dedicadas (`lib_serv.prg:11956-12309` e `11736-11954`). Regras de cadastro relevantes:
- Tipo de serviço cadastrável deve pertencer à lista da régua `_ISS_IRR_RET`.
- **Exclusividade genérico vs. específico**: não é permitido cadastrar simultaneamente uma regra
  "genérica" (sem cliente/fornecedor) e uma regra "específica" (com cliente/fornecedor) para a
  mesma combinação tipo de serviço + cidade origem + cidade destino — mensagens literais:
  *"Ja existe cliente/fornec Vazio nessa Orig/Dest"* e *"Ja existe Orig-Dest Generico para esses
  Codigos de IBGE"*. **[INFERÊNCIA]**: a lógica de precedência entre regra específica e genérica
  na leitura (`PesqAliqISS`) já foi confirmada na seção "Cálculo de ISS" (tenta específica, cai
  para genérica) — o cadastro apenas garante que as duas não coexistam.
- Códigos de tipo de serviço documentados na tela (`Id_DescrServico`, `lib_serv.prg:12407-12434`):
  `G`=Garantia, `S`=Seguro, `Q`=Seg. Quebra, `V`=Quebra Acidental, `K`=Cartão POSA (INCOMM),
  `H`=Habilitação de Celular, `M`=Market Place, `A`=Comissão adesão, `D`=Comissão vendas — note-se
  que **`I` (Instalação), o único tipo tratado por `GI_EmiteRPS`, não aparece nessa lista**,
  confirmando que o cadastro de retenção cobre um conjunto de tipos de serviço mais amplo do que o
  fluxo de instalação isoladamente.

### Vínculo de rastreabilidade — `GI_VinculaNotaFiscalNaOs`

`GI_VinculaNotaFiscalNaOs(certificado, numNF, serieNF, numPedido, numOS)`
(`lib_serv.prg:10017-10063`) **não gera nem calcula a nota** — apenas grava o número/série da NF
**do produto** (não da NFS-e do serviço) na Ordem de Serviço de instalação (`GI_OS.NUM_NF`/
`SERIE_NF`), para rastreabilidade entre a venda do produto e o agendamento da instalação. Duas
vias mutuamente exclusivas: chamada a API externa (arquitetura "i+5.0", `GI_AGENDA_VIA_API()`) ou
update direto na tabela local `GI_OS` (arquitetura legada). **Cuidado ao nomear equivalente em
Java**: o nome da função pode sugerir vínculo com a NFS-e do serviço, mas na verdade é a NF do
produto que originou a venda do serviço.

### Funções externas referenciadas (definidas fora de `lib_serv.prg`)

`pegaISS`, `PesqAliqISS`, `PegaIRR`, `IdAliqISS`, `GetEmite_NFS_NFE`, `DataRPS`, `GetSerie_NFS`,
`FilNFSe`, `nfseLayoutABRASF201c`, `nfseCalcVlrDeducISS`, `CalcBaseCOFINS`/`CalcBasePIS`, `RpsXml`/
`RpsXml_ABRASF_201c`, `RPSGeraArquivo`, `GravaCamposRefTribServ`, `fn_CFOP_NotaServico`,
`Gera_nfe`, `contabiliza`, `CONTAB_PRE`, `gravaSrv`, `imprnfs` — todas já documentadas nas seções
anteriores (`lib_nfse.prg`/`ganlib2-4.prg`) ou na seção "Reforma Tributária" abaixo. Parâmetros de
sistema (régua) usados: `_GI_FIL_EMISS_NFSE`, `_GI_VLR_EMITE_RPS`, `_GI_FIL_NAORPS`,
`_GI_FIL_RPSLOTE`, `_RPSIMPRESSOGAN`, `_ISS_IRR_RET`, `_RFS1975DTINI`, `_TABELAS_LOJA`,
`pis_default`, `cofins_default`.

---

## `trocas.prg` — aspecto fiscal do fluxo de trocas/devoluções

*(Seção compilada a partir de leitura orientada de `trocas.prg`, arquivo de ~21.800 linhas cujo
fluxo funcional completo de trocas/devoluções será documentado em fase própria; aqui reportam-se
apenas os trechos de emissão/cancelamento fiscal de NF encontrados dentro do fluxo de troca.
**Achado estrutural**: `trocas.prg` trata exclusivamente NF de produto/mercadoria — não há nenhuma
referência a `FNFSERV`/`FNFCONTR` (nota de serviço) nem a "nota complementar" no arquivo; a
funcionalidade de nota complementar vive em módulos separados, `emiss_nfcompl.prg` e
`emiss_nfcompl_new.prg` (fora do escopo de leitura desta análise — **recomenda-se ler esses dois
arquivos na próxima iteração de documentação de notas complementares**).)*

### Motor central de emissão: `montaMov()` → `prepara_nf()` → `NF_OUTRAS()`

`montaMov()` (`trocas.prg:5771`) monta a tabela de "de-para" entre o tipo de documento fiscal da
venda original e o tipo de documento fiscal da devolução/troca a ser emitido, via dois arrays
paralelos (`trocas.prg:5803-5804`):

```
xtpOri = "VO_VM_VN_MF_VF_XF_R4_R5_RM_RB_RU_D2_DV_DV_MD_MD_D4_D5_RR_BR_N1_N3_N2_N4_W1_W5_W3_W2_W4_VV"
xtpNovo="D2_DV_DV_MD_MD_XD_D4_D5_RR_RR_RR_VO_VM_VN_MF_VF_R4_R5_RM_BD_N2_N4_N1_N3_W2_W2_W4_W1_W3_RR"
```
Ex.: venda `VO`→devolução `D2`; venda `VM`/`VN`→devolução `DV`; venda com crédito `XF`→devolução de
crédito `XD` (projeto "Gestão de Créditos", RFS35955); `R4`/`R5`→`D4`/`D5`; `RM`/`RB`/`RU`→`RR`.
Caso especial: se o cupom `VN` tiver uma nota `VV` vinculada, o tipo de devolução é forçado para
`RR` em vez de `DV` (`trocas.prg:5864-5866`).

O array resultante alimenta o loop principal em `prepara_nf()` (`trocas.prg:6048`, iteração a
partir de `trocas.prg:6213`), que orquestra a preparação (observações, CFOP, filial de emissão,
regras de crédito) e delega a gravação/emissão efetiva à função de biblioteca compartilhada
**`NF_OUTRAS()`** (definida fora de `trocas.prg` — provavelmente `ganlib1.prg`/`ganlib5.prg`, fora
do escopo desta leitura), chamada em `trocas.prg:7654` (nota de devolução) e em `trocas.prg:12487,
12526, 12675` (notas de transferência entre filiais dentro do fluxo de troca). `trocas.prg` não
manipula `FR_NFE` diretamente — a tabela é apenas aberta (`trocas.prg:14389`); a gravação de
protocolo/chave/status de NFe acontece dentro de `NF_OUTRAS()`.

### Texto de observação da NF de devolução (referência ao documento fiscal de origem)

A observação gravada na NF de devolução varia conforme o regime de emissão da nota original
(`trocas.prg:7466-7489`):
- NFC-e (`SMOD_FISC=_MOD_FISCAL_NFCE`): *"Esta NF.Devolucao, refere-se Nota Fiscal emitida com
  base no Cupom Fiscal (NFC-e) numero:..., Serie:..."*
- SAT (`_MOD_FISCAL_SAT`): monta texto com número do CF-e/série SAT lidos da tabela `FR_SAT`.
- Cupom clássico ECF (série inicia com `"C"`): usa `IdCupomFiscal()` para achar o número do cupom.
- Caso contrário: *"Esta NF.Devolucao, refere-se a NF. [nf] [serie] Fil: [filial]"*.
- Variante para devolução no ato/entrega recusada (`rtip_troca==7`, CFOP 1949/2949): texto muda
  para *"Retorno de Mercadoria nao entregue referente ao Cupom Fiscal ..."* / *"...referente a NF.
  [nf] [serie]"* — e a nota é emitida **em nome da própria Fast Shop** (não do cliente), pois
  mercadoria recusada no ato nunca chegou a sair da posse do emitente (`trocas.prg:7615-7622`).
  **[INFERÊNCIA]** regra fiscal implícita: devolução simbólica sem saída real de posse.

### Regra "PCR Cancelamento" — cancelamento formal em até 24h

Quando a troca é tratada pelo "Novo Processo de Cancelamento" (`lNovo_Proc_Cancel`, calculado por
`TrataCancelamento24hTrocas()`, `trocas.prg:18435`), o tipo de documento fiscal a emitir muda:

```
// RFS36934 - PCR Cancelamento (Neuber Ramos, 09/01/2020)
if lNovo_Proc_Cancel
   xmov := if(xmov="DV","R2",if(xmov="RR","R3",xmov))
   AtualizaLOGCancTrocas()
Endif
```
*Fonte: `trocas.prg:7694-7701`.* Ou seja, o sistema distingue fiscalmente uma "devolução comum"
(`DV`/`RR`) de um "cancelamento formal dentro do prazo legal de 24h" (`R2`/`R3`), com propagação
para o log de cancelamento. Na consolidação final do processo (`trocas.prg:9837-9868`), quando o
flag `FTROCAS->RNOVOCANC` está ativo, o evento de rastreamento disparado é **`T01003` — "Nota
fiscal de venda cancelada"**, com webhook `orderCanceled` **referenciando a chave da NF original**
(não uma nova nota) — contraste direto com o caminho normal, que dispara **`T01001` — "Nota fiscal
de devolucao emitida"** (ou `T01005` para devolução de Venda Futura `VF→MD`) com webhook
`orderRefund` para cada NF de devolução efetivamente gerada (agrupadas via tabela de vínculo
`FTROCAS_CP`, que registra NF original × NF de devolução × tipo de documento).

### Regra "XF"/"XD" — Gestão de Créditos (RFS 35955)

`XF` é o tipo de documento de crédito (módulo "Gestão de Créditos"). Regra de não-geração de NF:

```
// se a Nota Fiscal "XF" esta sendo cancelada no mesmo dia, nao gera devolucao
// entao atualizar frsaid->scanc e lstcasam->ncanc e lstcasam->ndtcanc
lGerarDevXF := (frsaid->sdtdoc < Date() .and. frsaid->stipdoc=="XF") .and. GC_Ativo()
If !lGerarDevXF .and. frsaid->stipdoc == "XF"
   frsaid->scanc := .T.   // marca a nota original como cancelada diretamente, sem gerar NF "XD"
   ... UPDATE LSTCASAM SET NCANC=1, NDTCANC=Date() ...
```
*Fonte: `trocas.prg:7633, 7820-7839`.* Isto é: uma NF de crédito `XF` cancelada **no mesmo dia da
emissão** não gera nota de devolução `XD` — o cancelamento é aplicado diretamente na nota original
(`SCANC:=.T.`) e propagado à lista de casamento (`LSTCASAM`). Se o módulo "Gestor de Créditos"
estiver ativo, o cancelamento também é replicado no sistema externo via `MQOperacaoGC("CD", ...)`,
com erro literal *"Nao foi possivel efetuar o cancelamento no Gestor de Creditos"* em caso de
falha de integração (`trocas.prg:9161-9183`). Notas `XF` só permitem a operação "Cancelar" na tela
de trocas (nunca "Trocar" ou "Devolver") — vários campos ficam bloqueados na interface
(`trocas.prg:15224-15310`).

### Bloqueio de operações fiscais em notas FBA (Fulfillment by Amazon)

Regra recente (`DMND0002177`), replicada em três pontos do fluxo — impede qualquer
cancelamento/uso fiscal de nota marcada como FBA via `NotaFba(filial, numDoc, serie)`:
- Ao tentar cancelar (`trocas.prg:3803-3807`): *"Cancelamento bloqueado!^Esta é uma nota fiscal FBA
  (Fulfillment by Amazon).^Notas FBA não podem ser canceladas pelo módulo de trocas."*
- Ao digitar a NF a devolver/trocar (`trocas.prg:14483-14487`, bloqueio mais amplo que impede
  **qualquer** operação, não só cancelamento): *"Nao e permitido uso de notas do faturamento FBA"*.
- Repetição do bloqueio de cancelamento na tela de seleção Trocar/Cancelar/Devolver
  (`trocas.prg:15258-15262`).

### Gates de validação fiscal antes de iniciar a devolução

Sequência de validações aplicada logo após o operador digitar filial/NF/série a devolver
(`trocas.prg:14391` em diante), todas com mensagem literal:

| # | Regra | Mensagem literal | Fonte |
|---|---|---|---|
| 1 | NF anterior à data limite de troca configurada (`_DTLIMITETROCA`) | *"NF emitida em [data];Bloqueada operacao com NF anterior a [data-limite]"* | `trocas.prg:14497-14500` |
| 2 | NF paga em boleto com caixa ainda em aberto (regra `_BLOQ_BO_CX`, exceto tipos RM/R4/R5/RU) | *"NF paga em boleto lançada em caixa ainda em aberto.^Favor aguardar seu fechamento para prosseguir com a devolucao!"* | `trocas.prg:14533-14539` |
| 3 | NF de saída original não aprovada na SEFAZ (`Valida_NF_Saida_SEFAZ`, exceto tipos XF/MF) — dois sub-casos | Se aguardando captura de IMEI: *"NF Retira com IMEI pendente de Captura e nao aprovada pelo SEFAZ.^Para prosseguir devera primeiro capturar os IMEIs^pela tela de Separacao de Produto."* Senão: *"NF nao aprovada pelo SEFAZ e nem emitida em Contingencia."* | `trocas.prg:14554-14565` |
| 4 | Nota emitida como cupom fiscal (NFC-e/SAT/ECF) sem identificação do cliente via venda "VN" vinculada | *"Voce deve usar a VN para proceder a Devolucao..."* ou, se filial permite cupom sem VN mas é consumidor final: *"Nao eh possivel realizar devolucao para CONSUMIDOR.^Identifique primeiro o cliente!"* | `trocas.prg:14642-14645` |
| 5 | Tipo de documento fora da lista aceita para devolução neste módulo (`VM MF VF XF R4 R5 RB RM RU VO VN VQ BR N1 N3 W1 W3 W5 VV`) | *"Documento Nao liberado neste modulo para devolucao..."* | `trocas.prg:14647` |
| 6 | Tipo `R4` (exige devolução pela nota vinculada) | *"Realize a devolucao desta nf informando a nota fiscal R5/N3 !"* | `trocas.prg:14649-14650` |
| 7 | NF já cancelada, fora do fluxo de cancelamento em 24h | *"Documento Cancelado, Nao pode fazer Devolucao..."* — se dentro do fluxo de 24h (`isDVcomCancelamento()`), apenas informa e segue: *"Esta nota fiscal foi cancelada com  ^ficha de trocas no prazo de 24 horas"* | `trocas.prg:14653-14659` |
| 8 | Cupom (VN) já com processo de devolução em andamento, ou já cancelado | *"Cupon: [nnnnnn] Ja' tem processo de devolucao..."* / *"Cupom Cancelado, Nao pode fazer Devolucao..."* | `trocas.prg:14692-14698` |

### Nota de entrada de devolução por coleta (série S2 / `FNFS2`)

Quando a troca envolve coleta agendada (ORM), o fluxo posiciona a nota `FNFS2` gerada para a
coleta e propaga seus campos fiscais eletrônicos (chave NFe, protocolo, digest, `CSTAT`) para a
tabela de rastreio `FTROCAS_NF` e para o `ERENT` das notas de transferência subsequentes
(`trocas.prg:10299-10422`). Mapeamento de tipo de documento original → tipo da nota de entrada S2
(específico deste fluxo, distinto do mapeamento geral de `montaMov`): `R5→D5`,
`RM`/`RB`/`RU→RR`, `VM→DV`, `N3→N4`, `W1`/`W5→W2`, `W3→W4`. Mensagens de erro literais:
*"ORM vinculada a esta ficha nao foi localizada !"*, *"A N.F. Serie 2 para realizacao da coleta
ainda nao foi emitida !"*, *"A N.F. Serie 2 nao foi encontrada!"*, *"Nota Fiscal de Devolucao nao
foi encontrada!"*, *"Nao e possivel efetuar retorno de coleta de NF emitida no CD 63-Cajamar"*
(Regime Especial), *"A N.F. Serie 2 nao aprovada pelo SEFAZ e nem emitida em Contingencia."*,
*"Tipo de NF nao previsto para devolucao !"*. *Fonte: `trocas.prg:568-739`.*

### Notas de transferência entre filiais em Regime Especial / Operador Logístico

Quando a devolução envolve movimentação entre filiais em Regime Especial (tipos `TS, T5, WC, TW,
T7, TJ, T8, TZ, T1, RK, HK, TQ, TO, RV, TD, WD, WB, TK, WA`), o código gera um documento de
"Remito" no `ERENT` com tipo de movimento de destino mapeado (ex.: `TS→TE`, `TZ→ZT`, `TW→WT`,
`RK→K9` — comentário "DMND0001872 - Operador Logistico Fast Shop"), sempre propagando os campos
fiscais eletrônicos do documento original. Emissão automática de NF de devolução de transferência
danificada no CD Extrema:
```
If (erent->ttipdoc in {"WT","BW"} .and. erent->tfil == "6E")
   fnExtrema_EmiteNFDevol(erent->ttipdoc, <chave NF original>, pvRua, @nNFDevExt)
EndIf
```
*Fonte: `trocas.prg:10218-10424, 11183-11185` (comentário "CDEXTREMA - REQ082/REQ088").* A
impressão do DANFE é suprimida na primeira chamada de `NF_OUTRAS` (nota "proforma", movimento
`RK`) e reativada na segunda chamada (`trocas.prg:12520-12560`).

### Estorno de frete via PIX — caminho que não gera NF

```
If tipo == "F"
   If GravaEstornoPix('F', 'ESTORNO EXCLUSIVO FRETE', ...)
      MyAlert("Solicitacao de Estorno de Frete PIX registrada.^Aguardando Aprovacao Financeira da Tesouraria.")
      Loop   // encerra o fluxo aqui — NÃO segue para emissão de NF
```
*Fonte: `trocas.prg:15280-15290` (demanda "DMND0002137 - Estorno Automatico via Pix").* Confirma,
por contraste, que as demais opções do menu de troca (Trocar/Cancelar/Devolver) seguem para
emissão fiscal, enquanto "estorno exclusivo de frete" é puramente financeiro. Regra correlata:
estorno com coleta associada não é permitido quando o pagamento é PIX — *"O estorno com coleta nao
eh permitido.^Sera gerado um credito para este pedido."* — força geração de crédito em vez de
devolução monetária direta (`trocas.prg:3809-3812`).

---

## Funções adicionais localizadas em `ganlib1.prg`–`ganlib6.prg`

*(Seção compilada a partir de busca orientada nas bibliotecas compartilhadas, complementando as
funções já citadas inline nas seções anteriores — `GeraNotaServ`, `GeraNotaServ_Frserv`,
`GeraDadosRPS`, `CancNotaServ`, `PesqAliqISS`, `pegaISS`, `IdAliqISS`, `DataRPS`, `EhServCortesia`,
`CalcBasePIS`/`CalcBaseCofins`, já detalhadas acima com citação de linha. Esta seção acrescenta o
**processamento do retorno da prefeitura/Neogrid**, o **cálculo de impostos sobre garantia/seguro**,
a **regra de cancelamento específica do Rio de Janeiro**, a **geração de chave SAP**, a **montagem
de NF-e modelo 55 para serviço**, o **motor de cálculo IBS/CBS da Reforma Tributária** e o
**caminho legado de geração a partir de Nota de Débito**. Várias funções da lista original não
estão fisicamente em `ganlib1-6.prg`: `ProcessaNFSeIBSCBS`/`CalcTaxServ`/`GravaCamposRefTribServ`
estão em `lib_tax.prg`; `GeraNFServ_Automatico_Bonsai` está em `gan_467.prg`; `ObsValorAproxTributos`,
`nfseLayoutABRASF201c`, `GetEmite_NFS_NFE`, `GetSerie_NFS`, `ValidaDataCorteNFServ`,
`RetornaCodCidadeDNE`, `HashDadosIBSCBS` e `GeraTagsIBSCBS` estão em `lib_nfse.prg` — todas já
citadas nas seções anteriores deste documento.)*

### Mapa de localização (arquivo:linha)

| Função | Localização |
|---|---|
| `GeraNotaServ()` | `ganlib2.prg:53845` |
| `GeraNotaServ_Frserv()` | `ganlib2.prg:54217` |
| `pegaISS()` | `ganlib2.prg:53549` |
| `PesqAliqISS()` | `ganlib2.prg:3206` |
| `RPSCancelada()` | `ganlib2.prg:53594` |
| `GeraDadosRPS()` | `ganlib2.prg:54398` |
| `CancNotaServ()` | `ganlib2.prg:60918` |
| `RPSStatus()` / `RPS_Stat_Livro()` | `ganlib2.prg:60877` / `60858` |
| `PermiteCancNFS()` | `ganlib2.prg:61267` |
| `RPSGeraArquivo()` | `ganlib2.prg:61318` (~1.130 linhas) |
| `GeraChaveSAPNFServ()` | `ganlib2.prg:24271` |
| `DataRPS()` | `ganlib2.prg:81660` |
| `EhServCortesia()` | `ganlib3.prg:6833` |
| `retImpServ()` | `ganlib3.prg:53578` |
| `Cabecalho_NFE_Servico()` / `Dados_itens_Nfe_Servico()` | `ganlib3.prg:23007` / `23156` |
| `Posiciona_dados_NF_Servico()` / `Posiciona_dados_NF_Saida()` / `Posiciona_dados_NF_Referenciada()` | `ganlib3.prg:22924` / `23224` / `34983` |
| `IdAliqISS()` | `ganlib4.prg:15895` |
| `CalcBasePIS()` / `CalcBaseCofins()` | `ganlib4.prg:6684` / `6693` |
| `RetornoNFSeNormal()` | `ganlib4.prg:68212` |
| `RetornoNFSeCancel()` | `ganlib4.prg:68478` |
| `IdNumNFSeOrig()` (STATIC) | `ganlib4.prg:68757` |
| `cria_nfsrv()` / `GeraNfServ()` (legado) | `ganlib1.prg:69361` / `69531` |
| `CalcTaxServ()` / `GravaCamposRefTribServ()` / `ProcessaNFSeIBSCBS()` | `lib_tax.prg:515` / `599` / `2425` |
| `GeraNFServ_Automatico_Bonsai()` | `gan_467.prg:53664` (idêntica em `gan_467_old.prg:53561`) |

### Processamento do retorno da prefeitura/Neogrid — `RetornoNFSeNormal()`

`RetornoNFSeNormal()` (`ganlib4.prg:68212-68474`) lê o XML de retorno (`retNeoGridNFSe`) e extrai
`nRPS`, `nSerieRPS`, `cnpjPrest`, `nNFSe`, `dtEmisNFSe`, `nProt`, `cStat`, `xMotivo`, `tpRPS`,
`cErro`, `msgRet`, `msgCor`. Passo a passo:
1. **Validação de tag**: se a tag raiz não é `retnfse`, retorna `"E"` com *"Tag invalida retnfse"*;
   se a tag `retNeoGridNFSe` específica não é encontrada, retorna `"K"` (código que o chamador trata
   como "processado sem erro", ver abaixo) com *"Tag retNeoGridNFSe nao encontrada"*.
2. **Identificação de empresa/filial** pelo CNPJ do prestador, varrendo `GANEMP`.
3. **Casamento com a nota** por RPS+série, com **dois fallbacks de série**: tenta a série literal
   recebida no XML; se não achar, tenta a série "canônica" calculada por `GetSerie_NFS()`.
4. **Sucesso** (`nNFSe > 0`): grava `SITUACAO := cStat+'-'+xMotivo`, `VERINFSE`, `PROCOTOL`,
   `NFSEORIG`, `FNFE := nNFSe`, `FSTATUS := '2'`, `ENVIADO := .t.`; contabiliza a nota
   (`contabiliza("V",...)`); se cartão POSA (`FSUBCOD="K"` e `FFLAGCTB="1"`), contabiliza também o
   AVP.
   - **Cancelamento em cascata**: se `FNFE_CANC == 0` e já havia uma solicitação de cancelamento
     pendente (`!Empty(FNFSERV->FDTREQC)`) no momento em que a autorização finalmente chegou, o
     sistema **cancela automaticamente** a nota recém-autorizada, chamando
     `CancNotaServ(0,...,"CANC.AUTOMATICO")` — cenário de corrida entre pedido de cancelamento do
     serviço e confirmação de emissão pela prefeitura, resolvido a favor do cancelamento.
5. **Falha/rejeição** (`nNFSe == 0`): grava apenas `SITUACAO := xMotivo` e `ENVIADO := .t.`, sem
   alterar `FSTATUS`/`FNFE` — a nota permanece pendente de nova tentativa.
6. Todo retorno é logado na tabela `LOG_XML` (Oracle) com `ID_XML=100`.

O chamador (`ganlib3.prg:25877-25890`) trata o retorno assim:
```
cAcao := RetornoNFSeNormal( cArqXML, cArqXML_Nome, @cDescrRetorno )
lProcessou := (cAcao=="M" .or. cAcao=="K")
If cAcao == "M"
   ProcessaNFSeIBSCBS( cArqXML )   // Reforma Tributária — só roda em caso de sucesso ("M")
EndIf
```
Comentário do autor: *"PROCESSAMENTO IBS/CBS somente para NFSe NORMAL com a tag
'retNeoGridNFSe'"* (DMND0001942_NFSE, 17/12/2025) — o processamento de IBS/CBS do retorno nunca
roda em caminho de cancelamento, só no de emissão normal bem-sucedida.

### Processamento do cancelamento confirmado — `RetornoNFSeCancel()`

`RetornoNFSeCancel()` (`ganlib4.prg:68478-68754`) processa o XML `retcancnfse` de forma análoga:
- **Código de sucesso**: `cStat == "101"` (cancelamento aceito pela prefeitura). Qualquer outro
  valor de `cStat` grava apenas `SITUACAO := xMotivo`, sem efetivar cancelamento algum.
- Antes de localizar a nota, normaliza o número da NFSe via `IdNumNFSeOrig()` (STATIC,
  `ganlib4.prg:68757-68766`) — se o número recebido tem mais de 9 dígitos, reconstrói pegando os 4
  primeiros dígitos + últimos 5 dígitos (`Val(Left(cNumNFSe,4) + Right(cNumNFSe,5))`); workaround
  de formato numérico de layout de prefeitura.
- Localiza a nota por `FNFE` e, se o XML trouxer `cVerificaNFSe` (código de verificação), **exige
  que bata com `FNFSERV->VERINFSE`** antes de aceitar o casamento — evita associar o retorno a uma
  NFSe errada quando há reemissões com o mesmo número.
- Em caso de casamento confirmado: `FNFE_CANC := nNFSe`, `FCANCEL := .T.`, e dispara o fluxo
  completo de estorno contábil/financeiro chamando
  `CancNotaServ(0, femp, ffil, fnf, fserie, xMotivo, .f., fuserc, , lRetornoNFSe:=.t.)` — o
  parâmetro `lRetornoNFSe=.t.` faz `CancNotaServ` **pular a validação de prazo** (comentário do
  autor logo acima da função, `ganlib2.prg:60916-60917`: *"Quando True está sendo chamado do
  processamento de retorno da NFSe e deve processar sem validar o prazo"*).
- Log em `LOG_XML` com `ID_XML=101`.

### Regra de cancelamento específica do Rio de Janeiro — `PermiteCancNFS()`

`PermiteCancNFS()` (`ganlib2.prg:61267-61315`) contém uma regra de prazo **hardcoded e exclusiva**
para o Rio de Janeiro (identificado por `cFilialArq == "RIO DE JANEIRO"`), com duas condições
independentes, a que vencer primeiro bloqueia:
```
If cFilialArq == "RIO DE JANEIRO"
   If Date() > (dDataNota+30)
      MyAlert("Nao sera permitido o cancelamento da Nota de Servico^do Municipio do Rio de Janeiro,^pois ja passou o prazo de 30 dias da emissao.")
   If Date() > dDataLim   // dia 3 do mês seguinte à emissão
      MyAlert("Nao sera permitido o cancelamento desta Nota de Servico^do Municipio do Rio de Janeiro,^pois ja passou a data limite de cancelamento : "+DtoC(dDataLim))
```
Ou seja: (a) até 30 dias corridos da emissão, **e** (b) até o dia 3 do mês seguinte à emissão —
o cancelamento só é permitido se ambas as janelas ainda estiverem abertas. **Nenhum outro
município tem regra equivalente nesta função** — os demais dependem exclusivamente do prazo
genérico por `ALIQ_ISS.DIAS_CANC` (`fValDiasParaCancNFS`, já documentado na seção "Cancelamento").
**[VALIDAR COM FISCAL]** — confirmar se essa regra dupla ainda é exigida pela legislação municipal
carioca atual antes de portar.

### Dicionário de status do RPS — `RPSStatus()` / `RPS_Stat_Livro()`

`RPSStatus(status, lCompleto)` (`ganlib2.prg:60858-60913`) traduz o código de `FNFSERV->FSTATUS`
para texto: `"1"`/`"2"`→"Concluido"; `"3"`/`"4"`/`"6"`/`"7"`→"Canc.Dentro do Prazo";
`"5"`/`"8"`→"Canc.Fora do Prazo". Com `lCompleto=.t.`, acrescenta sufixo "já enviado" (para status
`{2,4,7,8}`) ou "não enviado". `RPS_Stat_Livro()` simplifica para apenas "Cancelado"/"Emitido"
(uso em livros fiscais). Este dicionário formaliza o conjunto de valores de `FSTATUS` observado
em outras rotinas do sistema (rpsgera.prg, manut_rps.prg) — confirma que **1/2/3/4/5/6/7/8 são
todos valores válidos e usados**, mais amplo que o conjunto `{0,1,2,3,6,7}` documentado no material
legado consolidado para o caminho Neogrid puro.

### Geração de chave para integração contábil/SAP — `GeraChaveSAPNFServ()`

`GeraChaveSAPNFServ()` (`ganlib2.prg:24271-24320`) gera `FNFSERV->FCHAVE_SAP` com prefixo fixo
`"SR"`:
- Se `FEMIT_NFE` (NF-e de serviço): `filial + Str(fnf,9) + fserie`.
- Senão, se a série não é `"A1"` (não é nota convencional) e a nota é posterior à data de corte de
  RPS da filial: usa o número oficial da NFSe (`FNFE`) ou, se ainda não retornado, o número de
  cancelamento (`FNFE_CANC`) — **prioriza o número oficial da prefeitura sobre o número interno do
  RPS** sempre que disponível.
- Caso contrário: chave interna tradicional `empresa + filial + Str(fnf,6) + fserie`.

### Montagem de NF-e modelo 55 para serviço — `Cabecalho_NFE_Servico()` / `Dados_itens_Nfe_Servico()`

Usadas apenas no caminho de NF-e de serviço (filiais habilitadas via `GetEmite_NFS_NFE`, cenário
"DF"), reaproveitando o layout padrão de NF-e de produto (`ganlib3.prg:23007-23221`):
- `MOD := "55"` fixo; condição de pagamento (`INDPAG`) derivada da condição cadastrada: `"1"` (a
  prazo) se `TCPG_VEN->VQUOT>1`, `"2"` (outros) se código `"ZZ"`, senão `"0"` (à vista).
- **Grupo ISS do item**, mesma regra de precedência "retido &gt; próprio" já vista em
  `GeraNotaServ`:
  ```
  If fnfserv->fissret>0
     vBC := nBaseCalc ; vAliq := fnfserv->faliqissrt
  Else
     vBC := IIf(fnfserv->fiss=0,0,nBaseCalc) ; vAliq := fnfserv->fiss
  EndIf
  ```
- **Base de PIS/COFINS com corte de data** (`_DTCORTERFS35930`): antes do corte, recalcula a base
  a partir do valor cheio; depois do corte, reaproveita os campos já pré-calculados
  `FBC_PIS`/`FBC_COF` (que já excluem o ISS, regra RFS 35930) — confirma que a mudança de regra de
  exclusão do ISS foi propagada tanto ao cálculo quanto à montagem do XML de NF-e.
- `Nfe_Servico_CodServico()` (`ganlib3.prg:23110-23133`) mapeia tipo de serviço → código textual
  fixo do item: `G`→"SERV_GARANTIA_ESTENDIDA", `S`→"SERV_SEGURO", `Q`→"SERV_SEGURO_QUEBRA",
  `V`→"SERV_QUEBRA_ACID.", `H`→"SERV_HABILITACAO", `C`→"SERV_COMISSAO".

### Cálculo de impostos sobre garantia estendida/seguro — `retImpServ()`

`retImpServ()` (`ganlib3.prg:53578-53623`) calcula ISS/PIS/COFINS sobre o **prêmio líquido** de
garantia estendida/seguro — **caminho de cálculo distinto do usado para os demais tipos de
serviço**, com **alíquota de ISS hardcoded em 2%** (não 5%, não consultada em `ALIQ_ISS`):
- **Antes do corte `_DTCORTERFS35930`** (regra antiga, por tipo):
  - `G` (garantia): ISS = `(prêmio líquido × régua _REPASSEGX) × 0,02` (repasse) `+ (prêmio
    líquido − custo) × 0,02` (comissão); PIS `1,65%`/`0,65%`; COFINS `7,60%`/`3%` (dupla alíquota
    conforme componente repasse/comissão).
  - `S`/`Q`/`V` (seguro/quebra/quebra acidental): mesma estrutura, réguas `_REPASSEGS`/
    `_COMISFASTGS`.
- **Depois do corte** (regra nova, RFS 35930): ISS = `(prêmio líquido − custo de reposição) ×
  0,02`; PIS = `CalcBasePIS(...) × 0,0165`; COFINS = `CalcBaseCOFINS(...) × 0,0760`.
**[VALIDAR COM FISCAL]** — a alíquota de ISS de 2% hardcoded para garantia/seguro contrasta com o
"padrão GAN" de 5% usado no restante do sistema para NFS-e comum; confirmar se essa diferença é
intencional (alíquota municipal específica para o item de lista de serviço de garantia/seguro) ou
resquício de parametrização desatualizada.

### Motor de cálculo IBS/CBS (Reforma Tributária) — `CalcTaxServ()` / `GravaCamposRefTribServ()`

`CalcTaxServ(codCidadeIBGE, codServico, valor)` (`lib_tax.prg:515-594`) é o motor de cálculo dos
três componentes da Reforma Tributária (IBS Estadual, IBS Municipal, CBS) para NFS-e. Lê uma linha
única de `ALIQ_ISS INNER JOIN SCADCID ON DIBGE=CODCID WHERE DCOD=? AND CODSERV=?` contendo CST,
classificação tributária e, para cada componente, alíquota padrão/efetiva/percentual de
redução/percentual de diferimento/alíquota de crédito presumido. Regra de composição da alíquota
aplicável por componente:
```
if ALIQ_EFETIVA > 0
   nAliquota := ALIQ_EFETIVA
elseif PRED > 0
   nAliquota := ALIQ_PADRAO - (ALIQ_PADRAO * (PRED/100))
else
   nAliquota := ALIQ_PADRAO
endif
VALOR := Round( BASE_CALC * (nAliquota/100), 2 )
```
🔴 **Possível bug identificado, alta prioridade de validação**: no bloco de cálculo do componente
**IBS Municipal** (`lib_tax.prg:563-564`), a condição de entrada usa a variável de **alíquota
efetiva da UF** (`hRet:IBS_UF:ALIQ_EFETIVA`) em vez da variável municipal
(`hRet:IBS_MUN:ALIQ_EFETIVA`) — padrão consistente com um copy-paste do bloco anterior sem ajuste
do prefixo. Na prática, isso pode fazer com que a alíquota efetiva municipal correta nunca seja
aplicada quando a alíquota efetiva estadual for zero mas a municipal não — **recomenda-se validar
com a área fiscal/tributária antes de portar essa lógica para Java**, pois afeta diretamente o
valor de imposto declarado.

`GravaCamposRefTribServ()` (`lib_tax.prg:599-651`, `PROCEDURE`) centraliza a gravação dos ~24
campos de IBS/CBS em `FNFSERV`. Base de cálculo:
```
nBaseCalc := ValorSemEncargos(fnfserv->fvr, fnfserv->fvl_enc, fnfserv->fnfdt)
           - descIncond (0) - vCalcReeRepRes (0)
           - fnfserv->fvriss        // ISS excluído da base de IBS/CBS
           - vPIS (0) - vCOFINS (0) // comentário: "PIS/COFINS estao sendo desconsiderados...
                                     //  porque nao sao destacados no XML"
```
Chama `CalcTaxServ(CidadeParaCalculoAliqServ(), FNFSERV->FTIPOSRV, nBaseCalc)` (já documentada na
seção "Diferença entre municípios" — decide cidade do cliente vs. cidade da filial conforme
`_NFSE_CALC_ALIQ_CLI`) e grava o resultado nos campos `IBSCBS_*`, `IBSUF_*`, `IBSMU_*`, `CBS_*`.

`ProcessaNFSeIBSCBS(xmlRetorno)` (`lib_tax.prg:2425-2961`) faz o caminho inverso: parseia o XML de
**retorno** da prefeitura (que ecoa as tags IBS/CBS originalmente enviadas) e grava na tabela
`NFSE_IBSCBS_RETORNO` via `INSERT` parametrizado de 35 colunas. Em caso de falha no `INSERT`
(bloco `TRY/CATCH`), grava log (`LogTXT("ProcessaNFSeIBSCBS","ERRO AO INSERIR
NFSE_IBSCBS_RETORNO.")`) e retorna `.F.`, **mas não propaga o erro** de volta ao chamador de forma
a afetar `cAcao` — como o `RetornoNFSeNormal()` que a invocou já retornou `"M"` (sucesso) antes
dessa chamada, **uma falha na gravação do retorno de IBS/CBS não impede a NFSe de ser considerada
processada com sucesso** — encadeamento não-transacional entre os dois passos, ponto de atenção
para reconciliação de dados na reescrita.

### Caminho legado de geração a partir de Nota de Débito — `cria_nfsrv()` / `GeraNfServ()`

`ganlib1.prg:69361-69704` contém duas variantes **mais antigas** de geração de nota de serviço (a
partir de `JNDEB` — Nota de Débito, ou de uma lista de itens em string posicional), que **não
passam por `GeraNotaServ()`** e replicam a lógica de forma independente, com **alíquotas
hardcoded diretamente no código-fonte**, sem qualquer consulta a `ALIQ_ISS`/`IdAliqISS`:
```
nISS=0.05        // 5% fixo
nCofins=0.076    // 7,6% fixo
nPis=0.0165      // 1,65% fixo
```
O valor bruto da nota é obtido por "gross-up" a partir do valor líquido da nota de débito:
`nValorServ = JNDEB->JVALOR / (1 - (nISS+nCofins+nPis))` (divisão pelo complemento da soma das três
alíquotas, 12,25%). Texto fixo gravado na observação da nota (`FDET1`):
*"EMITIDA NOS TERMOS DO DECR.44540/04 E PORT.SF 14/04"* — referência a decreto/portaria municipal
(presumivelmente São Paulo) exigida como texto obrigatório impresso na nota.
**[VALIDAR COM FISCAL]** — confirmar se este caminho legado ainda está em uso em produção; se
estiver, a reescrita precisa decidir conscientemente entre replicá-lo com as mesmas alíquotas
hardcoded (arriscado, pois não reflete atualizações de `ALIQ_ISS`) ou migrá-lo para o cálculo
centralizado de `GeraNotaServ`/`CalcTaxServ`.

### Layout de arquivo RPS legado — detalhamento adicional de `RPSGeraArquivo()`

Complementa a seção "Diferença entre municípios": `RPSGeraArquivo()` (`ganlib2.prg:61318-62450`)
delega a sub-funções por cidade (`RPSGeraArquivoBarueri`, `RPSGeraArquivoRJ`/
`RPSGeraArquivoRJImp`, `RPSGeraArquivoTaboao`, `RPSGeraArquivoVotorantim`, todas em
`ganlib3.prg:40374-40770`). Código de serviço municipal:
- **Barueri e Rio de Janeiro**: totalmente **hardcoded no código-fonte** (não em tabela) —
  ex. Barueri: `GT`/`GY`→`'010701217'`, `GI`→`'140601213'`, produto `6084` ou default→
  `'100503216'`; Rio de Janeiro: `GT`/`GY`→`'0107'`+`CODSERVMUN=010702`, `GI`→`'1406'`+`140602`,
  demais→`'1002'`+`100203`.
- **Votorantim e Taboão da Serra**: consultam dinamicamente `ALIQ_ISS` por IBGE+`CODSERV` para
  obter `ITEM_LISTA`/`ISS_RETIDO` — diferente das duas cidades acima.
- Indicador de retenção de ISS no arquivo: Taboão/Votorantim calculam via `ALIQ_ISS.ISS_RETIDO`
  combinado com pessoa jurídica; Rio de Janeiro usa valor hardcoded `0` ("sem ISS retido"); demais
  cidades usam hardcoded `"2"` (sem retenção) — **[VALIDAR COM FISCAL]** o hardcode de RJ/Barueri
  precisa virar dado configurável, não código fixo, na reescrita.

---

## `edinfimp.prg` — fora de escopo (confirmado)

`edinfimp.prg` foi verificado e **não tem relação com NFS-e/RPS/nota de serviço**. É a rotina de
**importação de EDI de notas fiscais de entrada de fornecedores** (compras), que grava as tabelas
`CABENT`/`DETENT` a partir de arquivos textuais recebidos de operadoras de EDI (Neogrid) —
domínio de fiscal de **entrada/compras**, já apontado como tal no modelo de dados
(`docs-claude/data-model/01-fiscal-saida.md`, seção `CABENT`). Os únicos termos que geraram falso
positivo no grep (`dtemissao`) referem-se à data de emissão da NF **de compra** recebida do
fornecedor, sem qualquer campo, tabela ou função relacionados a `FNFSERV`/`RPS`/`ISS`.
*Fonte: `edinfimp.prg:1-40` (cabeçalho e função `main()` lidos), grep de termos do domínio sem
ocorrências relevantes.*

---

## Pontos que exigem validação humana antes de qualquer reimplementação

1. 🔴 **Alíquota de ISS resolvida por pelo menos quatro caminhos de código diferentes**:
   (a) `pegaISS`/`IdAliqISS` com fallback silencioso de 5% (`ganlib2.prg:53575`,
   `ganlib4.prg:15898`, comentário do próprio autor: *"Aliquota padrao no GAN"*); (b)
   `SCADCID->DAL_ISS`, campo legado por cidade, sem diferenciação por tipo de serviço; (c)
   `fValCadAliqIss` (`lib_nfse.prg`), que consulta a mesma tabela `ALIQ_ISS` mas **alerta
   explicitamente** quando não encontra parâmetro; (d) `retImpServ()` (`ganlib3.prg:53578`), que
   usa **2% hardcoded** para garantia estendida/seguro, nunca consultando `ALIQ_ISS`; (e)
   `cria_nfsrv()`/`GeraNfServ()` (`ganlib1.prg:69361`), caminho legado a partir de Nota de Débito,
   com **5%/7,6%/1,65% hardcoded** (ISS/COFINS/PIS) sem qualquer consulta a tabela. Uma reescrita
   ingênua que escolha a fonte errada por tipo de fluxo pode gerar ISS incorreto sem qualquer
   sinalização de erro. **Decisão de negócio necessária**: qual deve ser a única fonte de verdade
   (recomenda-se `ALIQ_ISS` por município+serviço, sem fallback silencioso e sem exceções
   hardcoded para garantia/seguro ou para o caminho de Nota de Débito).
2. 🔴 **Possível bug no cálculo de IBS Municipal da Reforma Tributária** — `CalcTaxServ()`
   (`lib_tax.prg:563-564`) parece usar a alíquota efetiva **estadual** (`IBS_UF:ALIQ_EFETIVA`) como
   condição de entrada do bloco que deveria calcular o componente **municipal**, um padrão típico
   de copy-paste sem ajuste de prefixo. Se confirmado, a alíquota efetiva municipal correta pode
   nunca ser aplicada em certos cenários. **Validar com a área fiscal/tributária antes de portar.**
3. 🔴 **Cancelamento "fora do prazo" ainda assim aplicado internamente** para Suporte Digital e
   Instalação (`FCANCFORAP=.t.` + `FCANCEL=.t.` mesmo com prazo legal vencido perante a SEFAZ/
   prefeitura). Isso pode deixar o GAN e o órgão fiscal com visões divergentes sobre o status real
   da nota — precisa de confirmação do time fiscal sobre se essa é uma prática intencional
   (ex.: nota nunca chegou a ser transmitida) ou uma lacuna de controle.
4. 🟡 **Regra de prazo de cancelamento hardcoded para UF "SP"** dentro de
   `fValDiasParaCancNFS()`, aplicada a qualquer município cujo cálculo de prazo cruze o mês —
   validar se isso é intencional para todos os municípios ou bug histórico específico de SP.
   Adicionalmente, o **Rio de Janeiro tem uma regra de prazo totalmente separada e hardcoded**
   em `PermiteCancNFS()` (`ganlib2.prg:61267`, dupla janela de 30 dias corridos **e** até o dia 3
   do mês seguinte) que não é usada por nenhum outro município — confirmar se ambas as regras
   (a genérica por `DIAS_CANC` e a específica do RJ) devem coexistir ou se uma delas está obsoleta.
5. 🟡 **Regra específica por município (Pinhais, Osasco, Salvador, Mogi das Cruzes, filiais em
   `_NFSE_SERIE_NF`, e os códigos de serviço municipal hardcoded de Barueri/Rio de Janeiro em
   `RPSGeraArquivo()`) hardcoded no código-fonte**, não em tabela de configuração — qualquer novo
   município com peculiaridade de layout exigirá alteração de código, não apenas de parâmetro.
   Recomenda-se, na reescrita, mover essas regras para configuração externa por município.
6. 🟡 **Reforma Tributária (IBS/CBS) em NFS-e parece estar em desenvolvimento ativo** no momento
   desta análise (comentários datados de até fevereiro/2026) — confirmar com a equipe fiscal o
   estado real de produção/homologação antes de portar essa lógica. Adicionalmente, o
   encadeamento `RetornoNFSeNormal()` → `ProcessaNFSeIBSCBS()` **não é transacional**: uma falha
   ao gravar o retorno de IBS/CBS não impede a NFSe de ser considerada processada com sucesso —
   avaliar se isso é aceitável ou se a reescrita deve tratar isso como uma unidade atômica.
7. 🟡 **Layout legado de arquivo texto direto à prefeitura** (São Paulo/Rio de
   Janeiro/Barueri/Taboão da Serra/Votorantim, em `rpsgera.prg`/`manut_rps.prg`) parece coexistir
   com o mecanismo Neogrid mais moderno — confirmar quais desses municípios ainda usam
   efetivamente o mecanismo legado em produção antes de decidir se ele precisa ser portado à nova
   arquitetura ou pode ser descontinuado.
8. 🟡 **Múltiplos mecanismos de bloqueio de emissão por valor mínimo/cortesia coexistem**: o
   parâmetro `_GI_VLR_EMITE_RPS` é checado em pelo menos três pontos distintos
   (`EhServCortesia()`/`ganlib3.prg`, `GeraDadosRPS()`/`ganlib2.prg`, `GI_EmiteRPS()`/
   `lib_serv.prg`), cada um combinando a checagem de valor com uma condição adicional diferente
   (prefixo de certificado "GY", régua `_SUPORTEDIG`, ou nenhuma condição extra conforme o fluxo)
   — confirmar se a regra deveria ser unificada em uma única função de decisão.
9. 🟡 **Divergência de nomenclatura em `ISSIR_AtualizaNF()`** (`lib_serv.prg:12562-12564`): base de
   COFINS recebe o resultado de `CalcBasePIS()` e base de PIS recebe o resultado de
   `CalcBaseCofins()` — pode ser nomenclatura enganosa (cálculo correto) ou bug histórico nunca
   corrigido. Validar com a área fiscal antes de portar, pois afeta a base declarada de dois
   tributos federais.
10. 🟡 **Bloqueio de notas FBA (Fulfillment by Amazon) e regra "PCR Cancelamento" (24h)** dentro do
    módulo de trocas (`trocas.prg`) alteram o tipo de documento fiscal emitido/o comportamento de
    bloqueio de forma recente (2025/2026) — confirmar com o time de e-commerce/fiscal se essas
    regras estão completas e estáveis antes de portar.
11. 🟢 `rpsgera_tambore.prg` é código morto confirmado (ver seção "Diferença entre municípios") —
    **não portar**.
12. 🟡 **`PegaIRR()`, `aconfins()`, `apis()`, `SFDepara()`, `NF_OUTRAS()`,
    `fPodeCancelarNFS()`/`fPodeCancelarNFS_NFe()` (corpo detalhado) e `emiss_nfcompl.prg`/
    `emiss_nfcompl_new.prg`** (módulo de nota complementar propriamente dito, aparentemente
    separado de `trocas.prg` — ver seção dedicada) não foram lidos em detalhe dentro do escopo
    desta análise — recomenda-se cobri-los antes da reescrita final, especialmente
    `emiss_nfcompl*.prg` para completar a cobertura de "notas complementares".
