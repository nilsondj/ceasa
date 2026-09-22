# Fase 2 — Regras de Negócio: Natureza de Operação, Calendário e Dias de Prazo

> Domínio: `SNOP`, `CALENDARIO` (alias `CALEND`) + satélites `CALEND_FIL`/`CALEND_UF`/`CALEND_CID`/`EVENTO_DT`,
> `ECALEND` (feriados nacional/estadual/regional), `TFERIADO` (feriados fixos), `DIASIMPRM`.
>
> Modelo de dados de referência: [`docs-claude/data-model/10-precos-frete-parametros.md`](../data-model/10-precos-frete-parametros.md)
> (seções SNOP, CALEND, DIASIMPRM, QLOC). Este documento cobre as **regras de negócio** (não a
> estrutura de campos) desses três conceitos, reconstruídas lendo o corpo das funções relevantes.
>
> Fontes lidas: `mrpsnop.prg` (221 linhas, lido por inteiro), e busca dirigida + leitura de função
> completa em `ganlib1.prg` a `ganlib6.prg` (60-90 mil linhas cada, não lidos na íntegra), mais
> `gan_1.prg`, `gan_467.prg`, `caixa.prg`, `caixa_lib.prg`, `loja.prg`, `corretor_nfe.prg`,
> `lib_m1.prg`, `cadagenda.prg`, `cor_dtpgtef.prg`. Toda regra cita `arquivo.prg:linha`; deduções
> sem confirmação direta estão marcadas **[INFERÊNCIA]**.

## Resumo executivo — achados que exigem atenção antes de reimplementar

1. **`DIASIMPRM.DIASIMPRM` (o campo "dias de antecedência" propriamente dito) nunca é gravado com
   valor diferente de zero, em nenhuma versão do código encontrada** — o campo de entrada de dados
   correspondente está comentado na tela de cadastro há várias revisões do arquivo. Ainda assim,
   esse campo é lido e usado para calcular prazo em `lib_m1.prg:8712-8716`. Ver seção DIASIMPRM.
2. **Existe uma função corrigida `Retorna_CfOP_New()` (`ganlib4.prg:38493`) documentando 5 bugs
   (`[C1]`–`[C5]`) da função de produção `Retorna_CfOP()` — mas `Retorna_CfOP_New` não é chamada em
   lugar nenhum do código-fonte pesquisado.** A função com bugs conhecidos continua em produção.
   Ver seção "Determinação do CFOP/NOP".
3. **`SNOP` não tem nenhuma tela de manutenção (CRUD) localizada nesta pesquisa** — em todo o
   código pesquisado só há leitura (`DbSeek`) da tabela, nunca `add_rec`/`rec_lock`/gravação de
   campo. **[INFERÊNCIA]** É provável que a tabela seja povoada diretamente via SQL/DBA ou por uma
   rotina fora do conjunto de `.prg` varrido. Precisa confirmação humana antes de assumir que não
   existe fluxo de cadastro no sistema real.
4. **Existem três conceitos de "calendário" com nomes quase idênticos e nenhuma relação entre si**
   — `CALENDARIO` (alias `Calend`, coleta/entrega, tela dedicada), `ECALEND` (feriados
   nacional/estadual/municipal, consultada por `eh_feriado()`) e `CALEND_SEMANAL` (uma coluna de
   `CADAGENDA`, agenda de veículo/rota, sem relação com as duas tabelas anteriores). Ver seção
   "Três conceitos de calendário".
5. A tela de cadastro de `CALENDARIO` (`CadCalendario`, coleta/entrega) não teve nenhum ponto de
   **consumo** da regra encontrado no código pesquisado (fora da própria tela de manutenção e do
   texto do menu) — parece existir apenas como cadastro, sem nenhuma rotina fiscal/logística lendo
   `CALENDARIO`/`CALEND_FIL`/`CALEND_UF`/`CALEND_CID` para bloquear ou ajustar datas. **[INFERÊNCIA]**
   pode ser consumida por sistema externo (TMS/logística) fora do escopo varrido, ou ser
   funcionalidade morta.
6. Controle de acesso à manutenção de `CALENDARIO` usa um padrão de **nomes de usuário
   hardcoded concatenados com grupos de regua** (`ganlib3.prg:71329`) — mesmo antipadrão de
   segurança já documentado em outras áreas do sistema (ver `01a`/`01d` do índice de cadastros).

---

## Natureza de Operação (SNOP)

### O que é e como é usada

`SNOP` é o cadastro de **Natureza de Operação** do GAN — um CFOP simplificado/local, guardado com
dois componentes de chave: `NTIP` (`"E"` = Entrada, `"S"` = Saída) e `NOP` (código de 4 dígitos,
equivalente/derivado do CFOP fiscal real). O registro carrega a descrição textual (`NOPDESC`), que
é usada tanto para exibição em telas/relatórios quanto para compor a tag `natOp` do XML da NFe/NFSe.

A chave de busca é sempre montada concatenando o tipo (`"S"` ou `"E"`) com o código NOP, e um
`DbSeek` posiciona o registro para leitura — nunca há gravação:
- Saída: `snop->( DbSeek("S"+cnop) )` — `gan_1.prg:34818,35791,35900,53195,53477`; `ganlib1.prg:14145,16899,21309`
- Entrada: `snop->(dbseek("E"+erecomp->renop))` — `corretor_nfe.prg:1241`

Não foi localizado, em todo o código pesquisado, nenhum ponto de gravação em `SNOP` (nenhum
`add_rec`, `rec_lock` ou atribuição de campo do tipo `snop->campo := valor`). Todos os usos são de
leitura/validação. **[INFERÊNCIA — precisa validação humana]**: o cadastro provavelmente é mantido
fora do escopo de `.prg` varrido (SQL direto por DBA/fiscal, ou uma tela em outro módulo/sistema
não incluído nesta base). Isso é relevante para quem for reescrever: se o novo sistema precisar de
uma tela de manutenção de natureza de operação, ela **não tem equivalente funcional a portar** —
terá que ser desenhada do zero, e a lista real de naturezas de operação hoje ativas em produção
precisa ser levantada por outro meio (consulta direta à tabela Oracle).

*Fonte: grep de todas as ocorrências de `snop->` em `ganlib1-6.prg`, `gan_1.prg`, `gan_23f.prg`,
`gan_467.prg`, `gan_2.prg`, `fincentivo.prg`, `nfe_corretor.prg`, entre outros — nenhuma gravação
encontrada.*

### Atenção: não confundir com `MRPSNOP`

Existe uma tabela completamente diferente chamada `MRPSNOP` (log de importação de arquivos de
transferência do módulo de Supply/MRP — campos `DTPROC`, `CD`, `FILIAL`, `PRODUTO`, `LINHA`,
`QTDE_TRANS`, `NOTAFISCAL`, `SERIE`, `MSG_LOG`), populada pela rotina batch `mrpsnop.prg`. Apesar
do nome parecido, **não tem nenhuma relação com `SNOP`/Natureza de Operação fiscal**. O arquivo
`mrpsnop.prg` (lido por inteiro):

- Lê arquivos-texto `mrpsnop*.txt` de um diretório de troca com o Supply (`/home4/samba/mkt/`),
  um registro por linha, campos separados por `|` (data | CD | filial | produto | linha | qtde).
- Valida cada linha: CD precisa existir e estar na régua `_FILCD` (`mrpsnop.prg:125-131`); filial
  destino precisa existir (`:132-134`); produto precisa existir em `MAT` (mínimo 3 dígitos,
  `:135-136`) e pertencer à linha informada (`:138-140`); quantidade precisa ser `> 0` (`:142-144`).
  Mensagens de erro literais concatenadas em `cMsg`: `"Centro de Distribuicao nao existe|"`,
  `"Loja nao existe|"`, `"Produto nao existe|"`, `"Produto nao faz parte da Linha|"`,
  `"Qtde para Transferencia zerada|"`.
- Grava cada linha (válida ou não, com o log de erro) em uma tabela temporária `TMPSNOP` e, se
  `ddataproc` estiver vazio, replica para `MRPSNOP` (`mrpsnop.prg:146-194`).
- Ao final, gera uma nota de transferência via `MRP_GeraTransf()` (`:175`) e envia um e-mail com o
  CSV anexado para a lista de distribuição do parâmetro de régua `_MRPCALCEMAIL` (`:213-215`).
- Este achado replica e confirma uma observação já registrada no `data-model/10-...md:546`: uma
  primeira leitura ingênua do grep pode confundir os dois cadastros porque ambos usam o prefixo
  "snop" no nome do arquivo/tabela.

*Fonte: `mrpsnop.prg` (arquivo completo, 221 linhas); comparação com estrutura de `SNOP` no
data-model.*

### Determinação do CFOP/NOP de uma operação

O código NOP usado para buscar `SNOP` é determinado por lógica de negócio espalhada em várias
funções, não digitado livremente pelo usuário na maioria dos fluxos automáticos. As duas funções
centrais encontradas são:

#### `acfop()` — `ganlib5.prg:5397-5471`

Assinatura: `acfop(cCodCli, cFil_Ped, nSeq, lTemSubsT, lForcaDentroDoEstado, cCodPro, cTipoMovto)`.
Decide o CFOP de uma venda com base em:
1. Compara a UF da filial de venda (`ret_chuf(cFil_Ped)`) com a UF do cliente
   (`ret_chufCli(cCodCli,nSeq)`, ou a própria UF da filial se `lForcaDentroDoEstado`).
2. Se a UF do cliente é diferente da UF da filial → **operação interestadual**:
   - Se a cidade do cliente está na lista da régua `_zfmalc` (Zona Franca de Manaus) **e** o
     cliente é contribuinte (`IsContribuinte`) → CFOP `"6110"` (`ganlib5.prg:5432-5434`).
   - Senão, se contribuinte: CFOP `"6403"` quando `cTipoMovto == "VM"` **e** tem substituição
     tributária **e** existe convênio ICMS entre as UFs para o produto (`TemConvenio`), senão
     `"6102"` (`:5436-5441`).
   - Senão (não contribuinte): CFOP fixo `"6108"` — comentário no código mostra que a regra
     anterior diferenciava com/sem substituição tributária (`"6404"`/`"6102"`) e foi substituída
     por um valor único, com a razão documentada em comentário: *"RFS23292 - REQ01 - Mauro Suzuki -
     Calcular o ICMS da Operação Própria"* (`:5443-5449`).
3. Se a UF é a mesma (**operação interna**): CFOP `"5405"` com substituição tributária, senão
   `"5102"` (`:5453-5457`). Exceção: se a régua `_BGS2022` contém `"SIM"` **e** a filial de venda é
   `"01"`, o CFOP sem substituição passa a ser `"5104"` em vez de `"5102"` (`:5459-5465`) —
   parametrização específica de um projeto/programa chamado "BGS2022" restrito à filial 01.

*Fonte: `ganlib5.prg:5397-5471` (função completa).*

#### `Retorna_CfOP()` — `ganlib4.prg:38224-38473` (função de produção) — ⚠️ tem bugs conhecidos e não corrigidos

Assinatura: `Retorna_CfOP(cTipoMov, cCfop_Origem, cUforigem, cUfDestino, lSubstrib, cNota_devolvida,
cSerie_Devolvida, cCidade, lTRANSFERENCIA, lDevnoAto, cProduto)`. É uma tabela de decisão grande
(66 blocos `case`) que mapeia um **código de tipo de movimento interno de 2 letras** (`cTipoMov`,
ex.: `"VM"`=venda mercadoria, `"MF"`/`"VF"`=movimentação futura fiscal/não fiscal, `"DC"`/`"DR"`/`"6D"`
=devolução, `"TE"`/`"TS"`/`"TD"`/`"TQ"`=transferência entre filiais, `"RK"`/`"HK"`=armazenagem
externa, `"CM"`/`"C0"`/`"CG"`=devolução de compra, `"RR"`/`"R3"`/`"DV"`/`"R2"`=devolução de venda,
`"WC"`/`"WD"`/`"WE"`/`"WF"`=consignação, `"D0"`/`"G0"`=doação, `"TZ"`/`"WA"`=transferência com ICMS-ST
diferido, `"CE"`=`"1557"/"2557"`, `"RU"`=`"5910"/"6910"`, entre ~30 outros) para o CFOP final de 4
dígitos, ajustando o primeiro dígito conforme:
- `cIniCFOP` = `"1"`/`"2"` (entrada) ou `"5"`/`"6"` (saída), decidido por `ecadmov->TFUNC` (tabela
  `ECADMOV`, cadastro de tipos de movimento) cruzado com `cUforigem <> cUfDestino`
  (`ganlib4.prg:38252-38256`).
- Se `lSubstrib` (produto com substituição tributária), o sufixo do CFOP muda (ex.: `"403"`/`"404"`/
  `"411"` em vez de `"102"`/`"202"`, dependendo do bloco).
- Exceção total para Amazon FBA (`ehTipoMovFBA(cTipoMov)`): reaproveita os 3 últimos dígitos do
  CFOP de origem (`ganlib4.prg:38259-38261`).
- Fallback (`Otherwise`, `ganlib4.prg:38468-38469`): quando `cTipoMov` não bate com nenhum `case`
  explícito, o CFOP é composto por `cIniCFOP` + um sufixo de 3 dígitos lido de dentro da **string
  do parâmetro de sistema `REGUA("_RNOP")`** — uma tabela chave→valor codificada como texto livre
  (`at(cTipoMov, regua("_RNOP"))` localiza a posição do código de 2 letras e lê os 3 caracteres
  seguintes como sufixo do CFOP). Esse mesmo padrão de fallback aparece também em
  `ganlib2.prg:46666` e `trocas.prg:6476`. **[INFERÊNCIA]** `_RNOP` funciona como uma segunda
  tabela de mapeamento tipo-movimento→CFOP, editável via cadastro de régua, complementar (não
  substituta) à tabela `case` fixa no código.

**⚠️ Achado crítico — bug documentado e não corrigido em produção**: logo após esta função, o
próprio código-fonte contém um bloco de comentário (`ganlib4.prg:38476-38492`) intitulado
`"RETORNA_CFOP_NEW - Versao corrigida de Retorna_CfOP"`, seguido de uma segunda função completa
`Retorna_CfOP_New()` (`ganlib4.prg:38493-...`, mesma assinatura) que replica a lógica original
corrigindo 5 problemas, descritos literalmente no comentário:
- `[C1]` "Removidos os 3 blocos Default duplicados" — a função original chama `Default` duas vezes
  para os mesmos 3 parâmetros (`cNota_devolvida`, `cSerie_Devolvida`, `cCidade`) — visível em
  `ganlib4.prg:38230-38239` (`Default cNota_devolvida to " "` aparece 2×, etc.). Efeito prático
  nulo (`Default` é idempotente), mas indica código copiado/colado sem revisão.
- `[C2]` `"Substituido 'elseif !lSubstrib' por 'else' simples no bloco TE/TS (a condicao era sempre
  verdadeira e ocultava o caminho logico)"` — no bloco `case At(cTipoMov,"TE_TS_TD_TQ_TN_EQ")>0`
  (`ganlib4.prg:38326-38339`), a condição `elseif ! lSubstrib` depois de `if lSubstrib` é sempre
  verdadeira (é o `else` lógico do `if` anterior), mas por estar escrita como `elseif` com uma
  condição explícita, mascara que não há de fato uma terceira ramificação possível — **não é um bug
  funcional** (o resultado é o mesmo), mas o comentário do autor da correção indica que a forma
  original confundiu a leitura/manutenção do código.
- `[C3]` `"Removido 'R2' do case 'DF_D2_MD_R2': R2 agora e tratado exclusivamente no case 'DV_R2',
  onde recebe CFOP correto com ST"` — bug funcional real: na função original, `cTipoMov == "R2"`
  bate tanto no `case cTipoMov$"DF_D2_MD_R2"` (`ganlib4.prg:38347-38353`, que NÃO considera
  substituição tributária) quanto, mais abaixo, no `case at(cTipoMov,"DV R2")>0`
  (`ganlib4.prg:38378-38383`, que considera `lSubstrib`) — como `xharbour` `do case` executa o
  **primeiro** `case` que casar, `"R2"` sempre cai no primeiro bloco e a lógica de substituição
  tributária do segundo bloco nunca é alcançada para esse tipo de movimento.
- `[C4]` "unificação dos dois `case` para `VM`" — a função original tem dois blocos `case
  AT(cTipoMov,"VM")>0` separados, um para `!lSubstrib` e outro para `lSubstrib`
  (`ganlib4.prg:38355-38359`) — funcionalmente equivalente a um único bloco com `if/else`, mas o
  padrão duplicado quebra a leitura em relação ao resto da função.
- `[C5]` "código morto removido" — o par de blocos `case cTipoMov $ "VF MF" .and. lSubstrib` e
  `case cTipoMov $ "VF MF"` (sem condição de `lSubstrib`) logo em seguida
  (`ganlib4.prg:38361-38365`) produzem o **mesmo CFOP** (`"5922"/"6922"`) nos dois ramos — ou seja,
  o segundo `case` é sempre alcançável mas nunca muda o resultado; o autor da correção nota
  explicitamente que não sabe se isso é intencional (*"ATENCAO: o CFOP 5922/6922 foi mantido para
  os dois ramos porque o comportamento correto nao se alterou -- ajustar se houver CFOP distinto
  para a condicao lSubstrib=.T."*, `ganlib4.prg:38489-38491`).

**A função corrigida não está em uso**: uma busca por `Retorna_CfOP_New(` em todo o repositório
(fora da própria declaração da função) retorna **zero ocorrências** — nenhum outro `.prg` chama a
versão corrigida. Todos os ~154 pontos de chamada de `Retorna_CfOP(` no sistema continuam usando a
função original com o bug `[C3]` (tratamento incorreto de substituição tributária para devolução de
venda tipo `"R2"`). **Isso precisa ser levado ao time de negócio/fiscal antes da reescrita**: (a)
confirmar se o bug `[C3]` é real em produção hoje (gerar um CFOP de devolução sem considerar
substituição tributária quando deveria considerar), e (b) decidir se a reescrita em Java deve seguir
a lógica documentada como correta em `Retorna_CfOP_New` ou replicar o comportamento atual (com bug)
por compatibilidade histórica de CFOPs já emitidos.

*Fonte: `ganlib4.prg:38224-38492` (as duas funções e o comentário entre elas, lidos por completo).*

### Validação de Natureza de Operação em pedidos pendentes de faturamento

Em `gan_1.prg:39420-39480` (rotina de tratamento de pedidos com inconsistência antes de emitir
NF), há uma checagem específica: se `snop->NOP` (posição atual do cursor, herdada de uma leitura
anterior) é diferente do NOP gravado no pedido (`FCARPED->CNOP`), o código reposiciona
`snop->(DbSeek("S"+PadR(fcarped->cnop,5)))` e, se não encontrar (`eof()`), acumula o código de erro
`'4'` na variável `xx`, que gera a mensagem exibida ao operador:
**`"natureza operacao indevida "`** (junto de outras possíveis: `"tabela de precos nao existe"`,
`"codigo do cliente nao cadastrado"`, `"codigo cidade end.entrega nao cad."`), sob o cabeçalho
**`"DADOS INCONSISTENTES NOS PEDIDOS - comunique o faturamento"`**. O pedido com erro é reportado
mas processado condicionalmente (`IMPRNF()` só é chamado quando `xx` está vazio).

*Fonte: `gan_1.prg:39415-39520` (dois blocos quase idênticos, um para o caso "único pedido" e outro
para "todos os pedidos da filial").*

### Uso no XML da NFe/NFSe (tag `natOp`)

A descrição de `SNOP` (`NOPDESC`) compõe literalmente a tag `natOp` do cabeçalho da NFe/NFSe em
pelo menos 4 pontos de geração de nota diferentes:
- NFe de serviço padrão: `hNfe_Cabecalho:NATOP := troca_caract(AllTrim(snop->nopdesc)+"  "+erent->ttipdoc,...)` (`ganlib3.prg:21323`)
- NFSe: idêntico padrão com `fnfserv->ftipodoc` (`ganlib3.prg:23022`)
- Nota com fundamento legal (Art. 98 do RICMS): `snop->nopdesc + " - Art. 98 do RICMS  " + frsaid->stipdoc` (`ganlib3.prg:23368`)
- NFe de venda padrão: `snop->nopdesc + "  " + frsaid->stipdoc` (`ganlib3.prg:23390`)

Em todos os casos o texto é passado por `troca_caract(...)`, que substitui caracteres inválidos
para XML por `"."` antes de gravar na tag.

*Fonte: `ganlib3.prg:21309-21323, 23015-23022, 23360-23390`.*

### Relatório sumarizado por Natureza de Operação

`cor_rel_nop.prg` (título literal: **`"RELATORIO DE NATUREZA DE OPERACAO SUMARIZADO"`**,
`cor_rel_nop.prg:136`) e a rotina de impressão em `gan_467.prg:26280-26365` agrupam lançamentos de
entrada e saída por NOP, somando mercadoria+frete, IPI e COFINS por natureza de operação:
- Entradas: `snop->(seek("E"+tmpe->tmnop))`, impresso como `snop->ntip + "  " + tmnop + " " + snop->nopdesc` (`gan_467.prg:26296-26300`).
- Saídas: `snop->(seek("S"+tmps->snop))`, impresso como `snop->ntip + "  " + snop + " " + snop->nopdesc` (`gan_467.prg:26347-26351`).
- Quando calibrado para PIS/COFINS (`cal=="T"`), o relatório também recalcula uma alíquota efetiva
  (`round((tconfins*100)/(base),2)`) e a arredonda para uma das 3 faixas oficiais conhecidas:
  `7.6`, `4.6` ou `0` (`gan_467.prg:26307-26311`) — **[INFERÊNCIA]** parece ser um ajuste para as
  alíquotas monofásicas/cumulativas de PIS/COFINS previstas em lei, não documentado no código além
  dos 3 valores hardcoded.

*Fonte: `gan_467.prg:26280-26365`, `cor_rel_nop.prg:136`.*

---

## Três conceitos de "calendário" — atenção à confusão de nomes

O código usa três tabelas/estruturas distintas, sem relação entre si, todas com "calendário" no
nome ou conceito. É essencial não misturá-las na reescrita:

| Nome no código | Alias/tabela real | Conteúdo | Onde é usada |
|---|---|---|---|
| `CALENDARIO` | alias `Calend` (Oracle: `CALENDARIO`) | Datas de eventos com flags de coleta/entrega, por filial/UF/cidade | Só a própria tela de cadastro (`CadCalendario`) — nenhum consumo de regra de negócio encontrado |
| `ECALEND` | alias `ecalend` (nome Oracle real não confirmado nesta busca) | Feriados nacional/estadual/municipal, usados para cálculo de dia útil | `eh_feriado()`/`retorna_dia_util()` — usado em cálculo de vencimento e agendamento |
| `CALEND_SEMANAL` | coluna da tabela `CADAGENDA` | Calendário semanal de rota de um veículo de entrega | `cadagenda.prg` — módulo de roteirização de entregas, fora deste domínio |

Além disso, a checagem de "é feriado" mais usada no sistema (`feriado()`) **não consulta nenhuma
das tabelas acima** — consulta uma quarta tabela, `TFERIADO`, mais uma lista fixa hardcoded no
próprio código-fonte. Ver detalhamento abaixo.

*Fonte: grep completo por `calend` (case-insensitive) em `ganlib1-6.prg` e `cadagenda.prg`;
nenhuma ocorrência de `calend->` fora de `ganlib3.prg` (tela de cadastro) foi encontrada.*

---

## Calendário de Coleta/Entrega (CALENDARIO / alias `Calend`)

### Cadastro (CRUD completo, sem consumo identificado)

A única rotina que manipula `CALENDARIO` é a tela de cadastro `CadCalendario()` /
`edita_calendario()` em `ganlib3.prg:71307-72195` (replicada quase identicamente em
`ganlib3_new.prg`, `ganlib3_old.prg`, `ganlib3_old_090926.prg` — variantes históricas do mesmo
arquivo). Regras de negócio da tela:

- **Controle de acesso restrito e hardcoded**: só usuários cujo `sen_nome` está em
  `_desenv + "_ORLANDO_" + _ger_cd + _coordadmcd + regua("_ADM_PRAZOS_LOG")` podem abrir a tela;
  senão, mensagem **`"Acesso negado..."`** e a rotina retorna (`ganlib3.prg:71329-71332`). O
  literal `"_ORLANDO_"` embutido diretamente na concatenação (não como nome de grupo de régua) é o
  mesmo padrão de hardcoding de identidade de usuário já flagueado como problema em outras áreas do
  sistema (ver achados 🔴/🟡 do índice de cadastros, `00-cadastros-indice.md`).
- Só filiais do tipo CD (validado por `myat(ffir, regua("_FILCD")) == 0`) podem acessar; senão,
  **`"Filial invalida, somente permitido CD"`** (`ganlib3.prg:71334-71337`).
- Cada evento de calendário (`CALENDARIO`) tem: uma data (`DATA`), um evento associado
  (`ID_EVENTO_DT` → tabela `EVENTO_DT`, cadastro separado de tipos de evento — ver
  `CadEventoCalendario()`/`edita_eventocalendario()`, `ganlib3.prg:72453-72701`), e dois flags
  independentes S/N: `COLETA` e `ENTREGA`.
- Cada evento pode ser associado a **múltiplas filiais, múltiplos estados e múltiplas cidades**,
  através das tabelas satélite `CALEND_FIL`, `CALEND_UF`, `CALEND_CID` (relação N:N via
  `ID_CALEND`) — a tela apresenta 3 listas de múltipla escolha lado a lado (Filial/Estado/Cidade,
  `ganlib3.prg:71427-71433`), cada uma com opção especial `"XX T O D A S"` / `"XX T O D O S"` /
  `"T O D A S"` que, ao ser marcada, desmarca as demais opções individuais da mesma lista
  (`ganlib3.prg:71785-71797` e blocos análogos para UF e cidade) — ou seja, é mutuamente exclusivo
  escolher "todas" ou uma seleção específica, nunca as duas coisas.
- A escolha de cidade é filtrada pelas UFs já selecionadas (`aCidades` só lista cidades cujo `dUf`
  está em `aUfsSelec`, `ganlib3.prg:71875,71885`).
- Ao confirmar inclusão, o código gera o `ID_CALEND` via sequence Oracle
  (`SqlParse("SELECT S1_CALENDARIO.NEXTVAL FROM DUAL",...)`, `ganlib3.prg:71990`) e grava em
  cascata: `CALENDARIO`, depois `CALEND_CID`/`CALEND_UF`/`CALEND_FIL` para cada item marcado
  (`ganlib3.prg:72017-72073`). Em alteração, todas as associações são primeiro deletadas
  (`DELETE FROM CALEND_CID/UF/FIL WHERE ID_CALEND = ?`) e regravadas do zero
  (`ganlib3.prg:72089-72151`) — não há update incremental de associações.
- Exclusão (`K_DEL` no browse) remove em cascata `CALEND_CID`, `CALEND_UF`, `CALEND_FIL` e por
  fim `CALENDARIO`, com confirmação **`"Deseja Realmente Excluir Este Registro?"`**
  (`ganlib3.prg:71568-71589`).
- Mensagem quando não há registros cadastrados: **`"Nao ha registro cadastrado. Deseja Incluir
  Registro?"`** (`ganlib3.prg:71484`); ao esvaziar a lista após exclusão: **`"Nao ha registro
  cadastrados com os dados informados"`** (`ganlib3.prg:71593`).

**Nenhuma rotina fora desta tela de cadastro foi encontrada lendo `CALENDARIO`, `CALEND_FIL`,
`CALEND_UF` ou `CALEND_CID`** — não há bloqueio de agendamento de coleta/entrega, nem cálculo de
frete, nem nenhuma outra regra de negócio no código pesquisado que consulte essas tabelas para
decidir algo. As únicas outras duas ocorrências do texto "CALENDARIO" no sistema são itens de menu
(`"EVENTOS CALENDARIO"`, `"CALENDARIO"` em `gan_1.prg:12140-12141` e
`ss_gan_menu_perfil.prg:692`), que apenas abrem as telas de cadastro acima.
**[INFERÊNCIA — precisa validação humana]**: ou (a) o consumo real acontece em um sistema externo
(TMS/logística) que lê essas tabelas Oracle diretamente sem passar pelo GAN xHarbour, ou (b) essa é
uma funcionalidade cuja parte consumidora foi removida/nunca implementada no GAN e hoje serve
apenas como cadastro morto. Antes de portar esta funcionalidade para o novo sistema, confirme com o
time de logística se `CALENDARIO`/`CALEND_FIL`/`CALEND_UF`/`CALEND_CID` são efetivamente
consultados por algum processo (mesmo fora do GAN).

*Fonte: `ganlib3.prg:71307-72195` (funções completas), `ganlib3.prg:72198-72452` (`AtualizaBlocos`,
`AtualizaBlocosAlt`, funções de apoio que resincronizam as 3 listas de seleção com as tabelas
satélite ao entrar/sair da tela de edição — não alteram regra de negócio, só estado de tela).*

### Cadastro de Eventos (`EVENTO_DT`)

Cadastro simples e auxiliar de `CALENDARIO`: código sequencial (`S1_EVENTO_DT.NEXTVAL`) e descrição
livre (`DC_EVENTO`), sem outras regras (`ganlib3.prg:72453-72701`, funções `CadEventoCalendario()`
e `edita_eventocalendario()`). Título de tela: **`"CADASTRO DE EVENTOS CALENDARIO"`**.

---

## Feriados e Dia Útil (`feriado()` e `eh_feriado()`) — a regra de calendário efetivamente usada

Ao contrário de `CALENDARIO`, as duas funções abaixo **são amplamente usadas** em todo o sistema
para decidir datas de vencimento, agendamento de depósito bancário, emissão programada de nota e
liberação de rotinas de caixa. Nenhuma delas consulta a tabela `CALENDARIO`/`Calend` documentada
acima.

### `feriado(mpdt1)` — `ganlib1.prg:13480-13505`

Função mais chamada no sistema para "é feriado?" (encontrada em `caixa.prg`, `caixa_lib.prg`,
`caixa_lib_old.prg`, `caixa_old.prg`, `cor_dtpgtef.prg`, `cx_dep.prg`, `gan_23f.prg`, `loja.prg`,
`ganlib1.prg` (múltiplos pontos de cálculo de data de pagamento), `libintegra.prg`). O próprio
comentário do autor no código-fonte, acima da função, admite a natureza provisória da
implementação:

> `"funcao temporaria para verificacao de feriado devendo ser criado tabela com feriados da filial"`
> (`ganlib1.prg:13474-13475`, comentário original, sem data)

Apesar do comentário indicar intenção de evoluir para uma tabela por filial, a lógica atual é:
1. Abre a tabela `TFERIADO` (campos usados: `DATA`, `DESCRICAO`, `SR_RECNO`) e carrega **todas** as
   datas cadastradas em um array de até 100 posições (`declare mpav[100]`, `ganlib1.prg:13483`) —
   **limite fixo de 100 feriados cadastrados em `TFERIADO`**, sem tratamento de overflow se houver
   mais.
2. Verifica se a data informada bate com alguma das datas carregadas (`ascan(mpav,dtoc(mpdt1))`).
3. **Adicionalmente** (operador `.or.`, portanto essa checagem sempre roda mesmo se a tabela já
   confirmou), compara o "dia/mês" (`left(dtoc(mpdt1),5)`, formato `DD/MM`) contra uma lista fixa
   de feriados nacionais fixos, **hardcoded diretamente no código**:
   `"01/01 21/04 01/05 07/09 12/10 02/11 15/11 25/12"` (`ganlib1.prg:13505`) — respectivamente
   Confraternização Universal, Tiradentes, Dia do Trabalho, Independência, Nossa Senhora Aparecida,
   Finados, Proclamação da República e Natal. **Não inclui feriados móveis** (Carnaval, Sexta-Feira
   Santa/Paixão, Corpus Christi) nem feriados estaduais/municipais — esses, se existirem, só são
   cobertos se estiverem cadastrados em `TFERIADO` (passo 1-2).
4. Retorna `.T.` se qualquer uma das duas checagens encontrar a data.

*Fonte: `ganlib1.prg:13472-13505` (função completa).*

### `eh_feriado(p_data, pUF, pCidade)` / `retorna_dia_util(dt, pRetrocede, pUF, pCidade)` — `ganlib2.prg:29414-29556`

Função **diferente e mais sofisticada**, que consulta a tabela `ECALEND` (alias `ecalend`) com
suporte a granularidade nacional/estadual/municipal:
- Nível 1 (Nacional): usado quando `pUF` e `pCidade` não são informados — busca `ECALEND` com chave
  `space(2) + str(0,6) + <MM><DD>` (UF em branco, cidade zero).
- Nível 2 (Nacional + Estadual): quando só `pUF` é informado — busca também com `pUF + str(0,6) +
  <MM><DD>`.
- Nível 3 (Nacional + Estadual + Regional/Municipal): quando `pUF` e `pCidade` são informados —
  busca também com `pUF + str(pCidade,6) + <MM><DD>` (`ganlib2.prg:29448-29473`).
- Para cada nível, tenta primeiro uma busca "recorrente" (mês/dia, ano genérico em branco — feriado
  que se repete todo ano) e depois uma busca "específica" (ano+mês+dia exatos, feriado de uma data
  específica) — `ganlib2.prg:29474-29484`.
- Retorna assim que **qualquer** nível/busca encontrar um registro (`exit` nos dois `for`
  aninhados).
- A função tem um grande bloco de comentário morto (`ganlib2.prg:29489-29552`) com uma lista
  hardcoded de feriados de 2005 a 2008 (nomeados individualmente: Carnaval, Corpus Christi,
  Revolução Constitucionalista, Consciência Negra, Aniversário de São Paulo etc.) que **não está em
  uso** (todo o bloco está comentado com `*`) — evidência de uma implementação anterior por lista
  fixa que foi substituída pela tabela `ECALEND`, mas o código morto nunca foi removido.

`retorna_dia_util()` usa `eh_feriado()` para achar o próximo (ou anterior, se `pRetrocede`) dia que
não seja sábado, domingo nem feriado (`ganlib2.prg:29415-29430`).

*Fonte: `ganlib2.prg:29413-29556` (as duas funções completas).*

### Padrão de uso: ajuste de data para "próximo dia útil"

O padrão mais comum encontrado no código para calcular uma data de vencimento/depósito em dia útil
é: soma-se um número de dias de prazo, testa-se feriado com `feriado()`, soma mais 1 dia se for
feriado, e por fim testa fim de semana (`dow()==7` sábado, `dow()==1` domingo) empurrando para
segunda-feira. Exemplo completo em `caixa_lib.prg:4383-4386` (cálculo de data de compensação de
depósito bancário no fechamento de caixa):
```
diautil := date() + if(at(ffir,"01 19 09 11 28")==0 .and. (nx==5 .or. nx==6 .or. nx==14) .and. cz2#"D",2,1)
                   + if(dow(date()+1)==7,2, if(dow(date()+1)==1,1,0))
diautil := if(feriado(diautil), diautil+1, diautil)
diautil := diautil + if(dow(diautil)==7,2, if(dow(diautil)==1,1,0))
```
Padrão semelhante (sem a granularidade UF/cidade) aparece em `cor_dtpgtef.prg:51,63,78`
(cálculo de data de pagamento de TEF) e em 4 blocos análogos de `ganlib1.prg:45705-45778` (cálculo
de datas de parcela/pagamento), todos usando `do while dow(dtpg)=7 .or. dow(dtpg)=1 .or.
feriado(dtpg)` para varrer dia a dia até achar um dia útil.

Já `retorna_dia_util()`/`eh_feriado()` (com suporte a UF/cidade) é usado em contextos fiscais mais
recentes: `ganlib2.prg:58455` (prazo de entrega considerando UF do cliente e cidade do destinatário
via `scadgere->recidet`), `ganlib4.prg:63388` (validação de nova data de reagendamento).

### Uso em regra de negócio de PDV: `valida_ant()`

`valida_ant(zpv, zpv1, zpv2)` (replicada em `caixa.prg:1748-1759` e `loja.prg:4417-4428`, mesmo
corpo): só executa uma validação anti-duplicidade de faturamento **quando o dia corrente é
feriado** (`if feriado(date())`). Nesse caso, busca em `TLOJFAT` (ordem 3, chave
`tabela+pedido`) se já existe um registro faturado para o mesmo pedido/tabela; se existir e o
cliente (`zpv2`) for igual ao já faturado (`fccli`), retorna `.F.` (bloqueia nova ação — presume-se
reemissão/refaturamento indevido do mesmo pedido). **[INFERÊNCIA]**: a regra parece existir porque,
em dias de feriado, alguma rotina batch/automática de reprocessamento roda sem o mesmo controle
manual do dia a dia, criando risco de duplicar o faturamento de um pedido — mas a causa raiz exata
não está documentada no código, apenas o efeito (checagem condicional a `feriado()`).

*Fonte: `caixa.prg:1748-1759`, `loja.prg:4417-4428` (funções idênticas, arquivos irmãos caixa
principal e caixa de loja).*

---

## Dias de Impressão de Remessa (DIASIMPRM)

### Cadastro

Tela `CadImpressaoRm()` / `edita_impressaorm()` — `ganlib3.prg:70930-71304` (título **"CADASTRO DE
IMPRESSAO DE REMESSA"**). Regras de acesso e estrutura:

- Acesso restrito ao grupo de régua `_CTRL_CAD_IMP_RM`; senão **`"Acesso negado..."`**
  (`ganlib3.prg:70941-70944`).
- Só filiais CD (`regua("_FILCD")`); senão **`"Filial invalida, somente permitido CD"`**
  (`ganlib3.prg:70946-70949`) — mesma regra de restrição a CD usada em `CadCalendario`.
- Um registro por filial (chave `FILIAL`); tentar incluir uma filial já cadastrada gera
  **`"Codigo ja cadastrado!!!"`** (`ganlib3.prg:71217`).
- Cada registro tem 7 campos numéricos, um por dia da semana (`DOM`, `SEG`, `TER`, `QUA`, `QUI`,
  `SEX`, `SAB`), com validação de tela `Valid nX > 0` — ou seja, **a tela obriga todos os 7 valores
  a serem maiores que zero** para confirmar o cadastro/alteração (`ganlib3.prg:71229-71235`).

### ⚠️ Bug confirmado: o campo `DIASIMPRM` (coluna homônima da tabela) nunca é gravado

A tabela tem, além dos 7 campos de dia da semana, um campo próprio chamado `DIASIMPRM` (mesmo nome
da tabela) que deveria guardar um prazo de antecedência "geral". O código:
- Declara a variável local `nDiasImpr := 0` (`ganlib3.prg:71133`, e idêntico em todas as 3 versões
  históricas do arquivo: `ganlib3_new.prg:71223`, `ganlib3_old.prg:71000`,
  `ganlib3_old_090926.prg:71221`).
- A linha de tela que deveria capturar esse valor do usuário está **comentada** em todas as 4
  versões do arquivo: `//@12,28 get nDiasImpr Pict "99" Valid nDiasImpr > 0`
  (`ganlib3.prg:71237`, e equivalentes em todas as variantes).
- `nDiasImpr` é usado, sem nunca ter sido alterado desde a declaração, tanto no `INSERT INTO
  DIASIMPRM (...)` quanto no `UPDATE DIASIMPRM SET DIASIMPRM = ?, ...`
  (`ganlib3.prg:71265,71271-71272`) — ou seja, **toda gravação, em qualquer filial, sempre grava
  `DIASIMPRM.DIASIMPRM = 0`**, hoje e em todas as revisões anteriores do arquivo encontradas no
  repositório (não há regressão recente; o campo nunca funcionou nas versões disponíveis).
- Apesar disso, o valor é efetivamente **lido e usado** em `lib_m1.prg:8712-8716` (relatório de
  habilitação futura / monitor de NFe, contexto de linha telefônica — `HEX_RES`) para calcular
  `nPrazoRM` (prazo de remessa) e comparar com `fcarped->cdtacord` (data acordada com o cliente,
  `lib_m1.prg:8729-8732`) — como `nPrazoRM` é sempre `0` na prática, essa comparação de prazo
  **nunca tem efeito de antecedência real** (equivale a comparar apenas contra a data de hoje).
  **Isto precisa ser confirmado com o time de negócio antes da reescrita**: ou o campo era para ter
  sido preenchido manualmente direto no banco (contornando a tela quebrada), ou a regra está
  efetivamente inoperante há anos e pode ser removida/reescrita do zero na nova versão.

*Fonte: comparação de `ganlib3.prg`, `ganlib3_new.prg`, `ganlib3_old.prg`,
`ganlib3_old_090926.prg` nas linhas correspondentes à declaração/uso de `nDiasImpr`; consumo em
`lib_m1.prg:8710-8717`.*

### Uso real: prazo de emissão de remessa por dia da semana da entrega (`busca_prazo_remessa`)

A regra de negócio efetivamente funcional de `DIASIMPRM` está nos 7 campos por dia da semana,
consumidos pela função `busca_prazo_remessa(cFilialOrig, dDtEntrega)` — `ganlib4.prg:27446-27488`:

1. Calcula o dia da semana da **data de entrega prevista** (`dDtEntrega`, default hoje) via
   `dow()`.
2. Mapeia o dia da semana (1=domingo...7=sábado) para o nome da coluna correspondente
   (`DOM`..`SAB`) através de um `DO CASE` (`ganlib4.prg:27457-27472`).
3. Monta e executa `SELECT FILIAL, <coluna> FROM DIASIMPRM WHERE FILIAL = ?` (coluna montada
   dinamicamente por concatenação de string, não parametrizada — `ganlib4.prg:27476-27479`),
   retornando o número de dias de antecedência configurado para aquele dia da semana específico
   naquela filial.
4. Se não achar nenhum registro (ou `cCol` vazio), usa o **padrão do sistema `nDias := 5`**
   (comentário explícito no código: `"padrao do sistema para emissao de remessa"`,
   `ganlib4.prg:27451,27485-27486`).

Ou seja, a regra de negócio real é: **"quantos dias antes da data de entrega a remessa/romaneio
deve ser impresso/emitido" varia por filial (CD) e por dia da semana em que a entrega está
agendada** — por exemplo, entregas agendadas para segunda-feira podem exigir mais dias de
antecedência de impressão (para compensar o fim de semana) do que entregas de terça a sexta. O
valor default de 5 dias é usado sempre que a filial não tem registro em `DIASIMPRM` ou o dia da
semana não resolve (o que na prática, dado o `DO CASE` cobrir os 7 dias, só acontece se `dDtEntrega`
for inválida).

*Fonte: `ganlib4.prg:27445-27491` (função completa).*

---

## Metodologia

1. `mrpsnop.prg` foi lido por inteiro (221 linhas).
2. Para `ganlib1-6.prg`: localizados todos os pontos de escrita (`:=`, `replace`, `add_rec`,
   `rec_lock`) sobre os aliases `snop->`, `calend->`, `diasimprm->`, `qloc->`, seguido da leitura
   completa das funções que os continham; complementado por grep de declarações
   `FUNCTION`/`STATIC FUNCTION` por palavras-chave (`nop`, `feriado`, `diautil`, `calend`, `snop`),
   e por busca livre de texto (`snop->`, `calend`, `diasimprm`, `ecalend`, `tferiado`) para
   localizar consumidores fora das bibliotecas principais.
3. Toda regra cita `arquivo.prg:linha`; toda dedução sem confirmação explícita no código está
   marcada **[INFERÊNCIA]**. Mensagens de erro/alerta foram citadas literalmente.
4. As variantes históricas de arquivo (`ganlib3_new.prg`, `ganlib3_old.prg`,
   `ganlib3_old_090926.prg`, `ganlib5_.prg`) foram usadas apenas para confirmar se um bug/padrão é
   recente ou persistente ao longo do histórico do arquivo — não foram lidas por completo.
