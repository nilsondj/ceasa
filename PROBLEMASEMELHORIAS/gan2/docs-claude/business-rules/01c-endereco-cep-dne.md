# Regras de Negócio — Endereço, CEP e Base DNE (Correios)

> Reconstruído por engenharia reversa do código-fonte `.prg` (xHarbour/Harbour), banco Oracle (em
> migração progressiva a partir de DBF local). Escopo: `acertacep.prg`, `cor_cepped.prg`,
> `cad_scaddne.prg`, `atu_basedne.prg`, `atualizadne.prg`, `dne_excecao.prg`, `cor_dne_wcs.prg`, mais
> as funções relacionadas a CEP/DNE/cidade localizadas em `ganlib2.prg`, `ganlib5.prg`, `ganlib6.prg`,
> `lib_nfse.prg`, `libintegra.prg` e `cad_func_rm.prg`. Pressupõe como contexto o domínio de dados já
> documentado em `docs-claude/data-model/06-cadastros-cliente-fornecedor-geografia.md` (tabelas
> `SCADGER`, `SCADCID`, `SCADDNE`, `SCADIBGE`, `SCADGERE`). Trechos deduzidos sem confirmação direta
> estão marcados **[INFERÊNCIA]**.

## Visão geral do fluxo de endereço

O sistema mantém, para cada cliente/fornecedor (`SCADGER`) e para cada endereço de entrega alternativo
(`SCADGERE`), três "blocos" de endereço paralelos com o mesmo layout de campos (tipo de logradouro,
logradouro, número, complemento, bairro, CEP, código de cidade): endereço principal (sem sufixo),
endereço de cobrança (sufixo `CB`) e endereço de entrega (sufixo `ET`). O CEP é o campo-chave que
"puxa" automaticamente logradouro, bairro e cidade a partir da base `SCADDNE` — o usuário praticamente
nunca digita logradouro/bairro/cidade livremente; ele digita o CEP e o sistema preenche o resto
(função `BuscaCEP`, `ganlib2.prg:74524`). Exceção deliberada a essa regra existe e está documentada
abaixo em "Exceção de endereço sem validação de CEP".

Duas tabelas de apoio geográfico coexistem e são cruzadas constantemente:
- `SCADDNE` — base DNE dos Correios (CEP → logradouro/bairro/cidade/UF/`DCOD`), tratada como cache
  local, atualizável manualmente ou por importação em lote.
- `SDOMFISC` — tabela de "domicílio fiscal", com faixas de CEP (`DCEPINI`/`DCEPFIM`) associadas a um
  código de cidade (`DCOD`). Funciona como fonte de verdade paralela e por vezes divergente da
  `SCADDNE`: o sistema explicitamente compara "o que a DNE diz que é a cidade do CEP" contra "a faixa
  de CEP da cidade cadastrada no GAN via SDOMFISC" e trata a divergência caso a caso (ver
  `atu_basedne.prg`, `atualizadne.prg`).

## Formato e validação de CEP

- O CEP é digitado e armazenado nas telas com máscara `99999-999` (8 dígitos + hífen), mas as tabelas
  (`SCADDNE.CEP`, `SCADGER.RCEP*`, `SCADGERE.RECEPET`) guardam o valor **sem hífen**, sempre normalizado
  pela função utilitária `SoNumero()` (remove todo caractere que não seja `0`-`9`) antes de qualquer
  `DbSeek`/gravação (`ganlib1.prg:57981`, usada em `BuscaCEP` `ganlib2.prg:74547-74548`,
  `GetUF_SCADDNE` `ganlib5.prg:15782`, `RetornaCodCidadeDNE` `lib_nfse.prg:2019`, e em quase todos os
  pontos de busca por CEP no domínio).
- Validação sintática simples: `IsValidCEP(cCEP)` (`ganlib2.prg:75141-75149`) só verifica que os 5
  primeiros dígitos formam um número maior que zero e que a string com máscara tem exatamente 9
  caracteres (`99999-999`) — **não** valida dígito verificador nem que o CEP exista na base; é usada
  apenas na tela de captura (`@...Get cCEP...valid IsValidCEP(cCEP)`, `ganlib2.prg:74716`) como filtro
  de digitação.
- A validação "de verdade" — se o CEP existe e é utilizável — é feita por busca direta na tabela
  `SCADDNE` (ordem 1, chave `CEP`), nunca por um algoritmo de validação de CEP em si. Ou seja: **um CEP
  só é considerado "válido" no GAN se ele constar na base DNE local (`SCADDNE`)**, mesmo que seja um CEP
  real dos Correios.

## Busca de CEP e preenchimento automático de endereço (`BuscaCEP`)

Função central: `FUNCTION BuscaCEP(cCEP, cTipoLogr, cLogr, cBairro, nCodCid, lCEPUnico, cCidade, cTitulo, cOldCEP, lNoMsg, lCheckExist)` (`ganlib2.prg:74524-74598`). Regras extraídas:

- Parâmetro `lCheckExist = .T.` transforma a função num simples "existe/não existe" (`DbSeek` na
  `SCADDNE` e retorna lógico, sem alterar nenhuma variável de saída) — modo usado quando se quer apenas
  confirmar que um CEP está cadastrado, sem precisar dos dados de endereço (`ganlib2.prg:74538-74545`).
- Se o CEP digitado é diferente do CEP anterior (`cCEP <> cOldCEP`), todos os campos de saída
  (tipo de logradouro, logradouro, bairro, cidade, código de cidade) são **limpos antes da nova busca**
  (`ganlib2.prg:74550-74556`) — evita que resíduo do endereço anterior "vaze" para o novo CEP em caso de
  falha na busca.
- Ao localizar o CEP na `SCADDNE`:
  - Se `SCADDNE->TIPO_LOGR` está vazio, o CEP é tratado como **"CEP único"** (`lCEPUnico := .T.`) — CEP
    que corresponde a uma localidade inteira e não a um logradouro específico (bairro/vila pequena,
    grande usuário, etc.). Nesse caso só bairro e cidade são preenchidos, o logradouro fica em aberto
    para digitação manual (`ganlib2.prg:74559-74564`).
  - Caso contrário (`lCEPUnico := .F.`), tipo de logradouro, logradouro, bairro e cidade vêm todos
    prontos da `SCADDNE` (`ganlib2.prg:74565-74571`).
  - O código de cidade (`nCodCid`) sempre vem de `SCADDNE->DCOD` (`ganlib2.prg:74572`), isto é, **o
    vínculo do endereço do cliente com `SCADCID` passa pelo `DCOD` gravado na base DNE, não por uma
    busca direta cidade+UF**.
- Se o CEP não é localizado (`lReturn = .F.`) **e** a flag `lNoMsg` não foi passada como `.T.`, e desde
  que a rotina não esteja na pilha de chamadas de uma função marcada para suprimir mensagens (regra de
  negócio `NAOECHOAMENSAGEM`), o sistema exibe o alerta:
  > **"CEP nao localizado! Consulte a Intranet e clique no link < Busca de CEP >  para encontrar o CEP correto."**
  (`ganlib2.prg:74588-74594`, texto literal). Ou seja, a orientação padrão ao usuário para um CEP
  desconhecido é ir a uma tela de consulta manual na intranet — **não** existe (nesse ponto do código)
  fallback automático de consulta online; isso só foi resolvido pela extensão mais recente descrita em
  "Integração automática com a API dos Correios" abaixo.

## Tela de captura de CEP (`TelaCEP`) — orquestração completa do cadastro de endereço

`TelaCEP()` (`ganlib2.prg:74602-75137`) é a rotina de tela reaproveitada por praticamente todos os
cadastros de endereço do sistema (endereço principal, de cobrança, de entrega, de listas de casamento
`lstcobs`, etc., diferenciados pelo parâmetro `cAlias`/`cTitulo`). Regras relevantes:

- Ao entrar na tela com um CEP já preenchido, chama `BuscaCEP` imediatamente para popular os campos de
  exibição, e busca a cidade correspondente em `SCADCID` pela ordem 1 (`Str(nCodCid,6)`)
  (`ganlib2.prg:74687-74690`).
- Mostra na tela, lado a lado, a "Localidade" (nome/UF vindos de `SCADCID`) e a "Cidade" propriamente
  dita, que na verdade é o nome/UF do cadastro `SCADIBGE` localizado por `DbSeek(SCADCID->dibge)`
  (`ganlib2.prg:74713-74715`) — ou seja, a tela expõe deliberadamente os dois cadastros (`SCADCID` e
  `SCADIBGE`) lado a lado para que o operador perceba divergência entre eles.
- Ao confirmar um novo CEP, primeiro tenta `BuscaCEP` normal; se falhar **e** a tela foi habilitada para
  consulta aos Correios (`lBuscaCorreios = .T.`, parâmetro novo — ver seção de integração abaixo), exibe
  a mensagem de espera:
  > **"Aguarde... Consultando CEP na base dos Correios..."**
  e invoca `ProcessaCEP_Invalido()`; se o cadastro automático tiver sucesso, repete o `BuscaCEP`. Se o
  motivo do insucesso for `"TIPO_CEP"` (CEP promocional dos Correios, tipo 3), exibe:
  > **"CEP {cCEP} promocional, invalido para uso em logradouro (tipo nao permitido)."**
  (`ganlib2.prg:74733-74746`).
- **Regra de imutabilidade de UF/Município para pessoa jurídica cadastrada via Sintegra/Serasa**: se o
  cadastro é pessoa jurídica (`SCADGER->rpessoa == "J"`) e há um XML de consulta Sintegra/Serasa válido
  (`oXml:statusRetornoOk()`), o sistema compara o código IBGE do município atualmente cadastrado
  (`SCADCID->dibge`) com o código IBGE retornado pela consulta (`oXml:codMunicipioIBGE`). Se forem
  diferentes **e** o usuário logado não pertence ao grupo de acesso "_cadastro" (regra `Regua("_cadastro")`),
  a alteração é **bloqueada** e o CEP/endereço volta ao valor anterior, com o alerta:
  > **"Codigo IBGE constante em nosso cadastro {IBGE ou <Vazio>}, cidade: {cidade ou <Vazio>} difere do codigo IBGE retornado pelo Sintegra: {IBGE retornado}. Contate a Equipe de Cadastro (Matriz)."**
  (`ganlib2.prg:74820-74841`). Se o usuário **é** do grupo "_cadastro", a divergência é permitida e o
  sistema apenas assume número/complemento vindos do XML.
- Regra análoga para código de município via CEP da Serasa (`cCepSerasa`): se o código de cidade do CEP
  antigo (buscado na `SCADDNE`) difere do novo código de cidade **e** o usuário não é do grupo
  "_cadastro", bloqueia com:
  > **"UF/Municipio informados diferem dos retornados pela consulta. Entre em contato com a Equipe de Cadastro"**
  (`ganlib2.prg:74799-74810`), e também:
  > **"Codigo do municipio IBGE do CEP informado difere daquele atualmente cadastrado"**
  (`ganlib2.prg:74842-74859`), ambas revertendo o formulário ao estado anterior.
- Para pessoa física (`RPESSOA <> "J"`), ou quando não há dados de Serasa, a única checagem de
  consistência de UF é sobre o título da tela "End. Entr." (endereço de entrega): se a UF nova
  (`scadcid->duf`) difere da UF anteriormente carregada (`cOldUF`), bloqueia com:
  > **"UF informada diferente da atualmente cadastrada. Entre em contato com a Equipe de Cadastro"**
  (`ganlib2.prg:74879-74887`) — **[INFERÊNCIA]**: essa restrição parece existir para impedir que a troca
  de CEP no endereço de entrega mude silenciosamente o estado de destino de uma nota fiscal já
  planejada/calculada (impacto fiscal de ICMS interestadual), sem passar pela equipe de cadastro.
- **Zeragem de número/complemento ao trocar de CEP**: sempre que o CEP muda em relação ao anterior
  (comparação por título de tela: "Cobranca" vs `RCEPCB`, "Entrega" vs `RCEPET`), número e complemento
  do endereço são limpos (`cNum := Space(6)`, `cComplem := Space(20)`), forçando o usuário a redigitar —
  regra de segurança para não deixar número de uma rua associado, por engano, a outro logradouro
  (`ganlib2.prg:74870-74901`). A mesma zeragem já ocorre em `dne_excecao.prg` e `cor_cepped.prg`, ver
  abaixo.
- **Validação do "Tipo de Logradouro" contra a tabela de abreviações `DNE_ABREV`**: após a digitação
  manual do tipo de logradouro (permitida apenas quando o CEP é "único" — `lCEPUnico`), o sistema
  confirma que o valor digitado existe em `DNE_ABREV.ABREV` (busca direta na tabela DBF ou via SQL,
  dependendo se já migrou para Oracle); se não encontrar, alerta:
  > **"Foi digitado algum caracter indevido no campo Tipo!"**
  (`ganlib2.prg:75075-75091`).
- Campos obrigatórios reforçados nesta tela, cada um com mensagem própria:
  > **"O campo NUMERO e' de preenchimento obrigatorio."** (`ganlib2.prg:75102-75105`)
  > **"E obrigatorio informar o tipo de moradia !"** (`ganlib2.prg:75106-75109`, campo Tipo de Imóvel)
  > **"Nao foi localizado a cidade com codigo {código}."** (`ganlib2.prg:75097`, quando `nCodCid` não
  existe em `SCADCID` — indica inconsistência entre `SCADDNE.DCOD` e `SCADCID.DCOD`)

## Vínculo CEP → Cidade → IBGE, e o que ocorre quando o cadastro de cidade está incompleto

- O caminho de resolução é sempre em cadeia: `CEP` (digitado) → `SCADDNE.DCOD` (código de cidade
  interno do GAN) → `SCADCID` (nome/UF da cidade, mais alíquotas fiscais) → `SCADCID.DIBGE` →
  `SCADIBGE` (nome oficial/UF conforme tabela IBGE, usado no XML de NF-e/NFSe).
- Quando a `SCADDNE` tem um CEP cadastrado mas `DCOD` está zerado ou nulo (nunca vinculado a uma
  cidade), o vínculo fica quebrado silenciosamente na tela (o `DbSeek` em `SCADCID` por
  `Str(nCodCid,6)` falha, e a tela mostra a mensagem "Nao foi localizado a cidade com codigo 000000.").
  As rotinas `atualizadne.prg` e `atu_basedne.prg` (ver abaixo) existem especificamente para varrer e
  corrigir registros da `SCADDNE` com `DCOD` ausente ou inconsistente com `SDOMFISC`/`SCADCID`.
- Se o código de cidade aponta para uma cidade cujo `SCADCID.DIBGE` está vazio (sem código IBGE
  cadastrado), a tela `TelaCEP` ainda exibe o campo "Cidade" vazio/incompleto (o `DbSeek` em `SCADIBGE`
  falha e retorna vazio), mas isso **não bloqueia** a gravação do endereço em si — o bloqueio pelo
  código IBGE só acontece no fluxo específico de comparação com Sintegra/Serasa descrito acima. Um
  endereço com cidade sem IBGE cadastrado tende a gerar falha **depois**, no momento de emissão de
  NF-e/NFSe (que exige `cMunFG`), não no cadastro do endereço em si — **[INFERÊNCIA]**, baseada na
  ausência de qualquer checagem de IBGE obrigatório nas rotinas de cadastro de endereço lidas.

## Exceções de cidade duplicada com o mesmo nome em UFs diferentes

O comentário do próprio autor em `cad_scaddne.prg` (bloco de código legado, hoje comentado/desativado,
linhas 236-290) documenta explicitamente um problema de dados: existem cidades brasileiras com nomes
idênticos em UFs diferentes — o exemplo citado no código é **"QUEIMADOS"**, que existe no Ceará, no
Paraná e no Rio de Janeiro, cada uma com `DCOD`/`DIBGE` diferentes:
```
DCOD     DCID                   DUF   DCEP    DIBGE
6904     QUEIMADOS              CE    62886   2305233
9169     QUEIMADOS              PR    85137   4109401
2574     QUEIMADOS              RJ    26300   3304144
```
(`cad_scaddne.prg:239-245`, comentário literal do autor). A rotina legada resolvia isso construindo uma
lista de todas as cidades homônimas cuja faixa de CEP (via `SDOMFISC`) contivesse o CEP digitado, e
apresentando ao operador uma tela de escolha (`myachoice`) quando havia mais de uma opção
(`cad_scaddne.prg:236-297`). Essa lógica está **comentada/inativa** no código atual (envolvida em
`/* ... */`), então a implementação vigente de `cad_scaddne()` (linhas 1-154) não trata mais esse caso
de homonímia de forma automática — ela apenas pede tipo de logradouro, endereço, bairro, cidade e UF
digitados manualmente pelo operador de cadastro, contando com o CEP e a faixa `SDOMFISC` apenas para
achar **um** código de cidade candidato, sem desambiguação por escolha explícita
(`cad_scaddne.prg:60-63`). **[INFERÊNCIA]**: a funcionalidade de escolha manual foi provavelmente
substituída pela exigência de já ter o `DCOD` correto vindo do fluxo `viewseek`/`test_seek` de cidade
antes de gravar.

## Lista de exceções hardcoded de mapeamento Cidade+UF → código de cidade (`atu_basedne.prg`, `atualizadne.prg`)

Tanto `atu_basedne.prg` (linhas 117-265 e 288-436, duplicadas para os ramos Oracle/DBF) quanto o
comentário legado em `atualizadne.prg` contêm uma extensa cadeia de `ElseIf AllTrim(SCADDNE->CIDADE)=="<NOME>" .And. SCADDNE->ESTADO=="<UF>" → nCodCid := <código fixo>` — um mapeamento manual, hardcoded
no próprio programa, de mais de 60 pares (Cidade, UF) para o `DCOD` correto da `SCADCID`
(`atu_basedne.prg:117-265`). Isso é usado **como prioridade mais alta** ao decidir a que código de
cidade do GAN um novo registro importado do arquivo dos Correios deve ser vinculado, **antes** de
tentar casar automaticamente pelo nome retornado pela consulta a `SDOMFISC`/`SCADCID`
(`atu_basedne.prg:261-265`: só cai no `ElseIf AllTrim(SCADDNE->CIDADE)==AllTrim(hReg:DCID) ...` como
penúltima alternativa, e no cache do último município processado — `cUltCid`/`cUltUF`/`nUltCodCid` —
como alternativa anterior a essa, para acelerar a importação quando vários CEPs seguidos são da mesma
cidade).

Isso é uma regra de negócio não óbvia e frágil: a lista existe porque, historicamente, a comparação
automática de nome de cidade entre a base dos Correios e a `SCADCID`/`SDOMFISC` do GAN **falhava** para
essas ~60 cidades (provavelmente por diferenças de grafia/acentuação/abreviação entre as duas bases —
**[INFERÊNCIA]**, não há comentário explícito do autor além do próprio código repetir a mesma lista
duas vezes no mesmo arquivo). Qualquer reimplementação em Java deve preservar essa tabela de exceções
como dado de configuração, não como lógica de comparação de string "inteligente" — o comportamento
observado é uma tabela de-para fixa, não um algoritmo de fuzzy-match.

## Manutenção manual de novo CEP na base DNE (`cad_scaddne.prg`)

Tela para inclusão manual de um CEP que não existe na `SCADDNE`, usada tipicamente quando o Cadastro
recebe um chamado de suporte pedindo correção de endereço. Regras:

- Restrição de acesso: **não há** checagem de grupo nesta rotina especificamente (diferente de
  `cor_cepped.prg`/`dne_excecao.prg`), mas o formulário exige o login de quem está fazendo a inclusão e
  um número de chamado (`lnChamado`), ambos obrigatórios (`cad_scaddne.prg:47-48`), para rastreabilidade.
- Antes de gravar, avisa sempre:
  > **"ESSE CADASTRO NAO PODE SER FEITO ERRADO...!^^ Entre no site: www.correios.com.br e confirme os dados atraves do CEP"**
  (`cad_scaddne.prg:34`) — ou seja, a fonte de verdade oficial esperada pelo processo manual é o site
  público dos Correios, consultado visualmente pelo operador (não há, nesta versão ativa, chamada
  automática a uma API).
- Fluxo de validação em cascata:
  1. A cidade+UF digitadas precisam existir em `SCADCID` (ordem 2, chave composta cidade+UF); se não,
     bloqueia com **"Cidade nao cadastrada no GAN."** (`cad_scaddne.prg:60,128`).
  2. O CEP não pode já existir na `SCADDNE`; se existir, bloqueia com **"CEP ja existe na base DNE do
     GAN."** (`cad_scaddne.prg:61,125`).
  3. A cidade encontrada precisa ter uma faixa de CEP cadastrada em `SDOMFISC` (busca por `DCOD`); se
     não houver faixa, bloqueia com **"Nao foi encontrado faixa de CEP para o CEP inserido."**
     (`cad_scaddne.prg:62,122`).
  4. O CEP digitado precisa estar dentro da faixa `DCEPINI`-`DCEPFIM` da `SDOMFISC` daquela cidade; se
     estiver fora, bloqueia com **"CEP nao pertence a faixa de CEP dessa cidade"**
     (`cad_scaddne.prg:67,119`) — **essa é a validação central de integridade geográfica do cadastro
     manual de CEP**: só se pode incluir um CEP novo se ele cair dentro da faixa fiscal já reconhecida
     para aquela cidade.
- Ao gravar com sucesso: mostra **"CEP cadastrado com sucesso."** (`cad_scaddne.prg:101`), grava log
  textual em arquivo (`Logtxt(...,"scaddne")`) com todos os dados do novo CEP, usuário, solicitante e
  chamado (`cad_scaddne.prg:103-107`), e **envia um e-mail automático** para
  `cadastros@fastshop.com.br` com o assunto **"NOVO CEP CADASTRADO NO SISTEMA"** contendo o mesmo texto
  do log (`cad_scaddne.prg:111-116`). Não há aprovação prévia — a gravação e o e-mail acontecem no
  mesmo fluxo, o e-mail funciona como notificação/auditoria pós-fato, não como controle bloqueante.
- Um bloco inteiro de código anterior (comentado, linhas 156-375, datado de 14/10/2009) mostra que a
  versão antiga desta mesma rotina usava índice de ordem 3 na `SCADDNE` e tratava também o caso de
  múltiplas cidades homônimas (mesmo problema de "QUEIMADOS" descrito acima) com tela de escolha — hoje
  substituído pela versão mais simples ativa no topo do arquivo.

## Correção de faixa de CEP em massa (`acertacep.prg`)

Rotina de manutenção em lote que corrige, para uma faixa inteira de CEPs (`CEP Inicial` a `CEP Final`),
o código de cidade (`DCOD`) de todos os registros da `SCADDNE` dentro dessa faixa, atribuindo-os à
cidade escolhida pelo operador (`acertacep.prg:18-32`). Regras:

- A validação do CEP final exige que ele seja maior ou igual ao inicial, a menos que o usuário
  pressione ESC no campo (`Valid LastKey()=5 .or. lcCepFin >= lcCepIni`, `acertacep.prg:28`).
- A cidade de destino é validada contra `SCADCID` pelo código numérico digitado (`SeekCid`,
  `acertacep.prg:114-125`) — se não encontrar, o `Get` não avança.
- Toda alteração passa por confirmação explícita: **"Confirma acerto da faixa de CEP acima? (S/N)"**
  (`acertacep.prg:38`).
- A rotina atualiza **três tabelas em conjunto** para manter a consistência:
  1. `SCADDNE` — `CIDADE`, `ESTADO` e `DCOD` de todos os registros com `CEP` na faixa;
  2. `SDOMFISC` — reescreve `DCEPINI`/`DCEPFIM` da cidade escolhida para exatamente a faixa informada
     (ou seja, redefine a própria faixa fiscal oficial daquela cidade, não apenas corrige registros
     órfãos!) — comentário do autor: `"Ajustar tambem no sdomfisc - vgenovez"` (`acertacep.prg:58-65`);
  3. `SCADGERE` — atualiza `RECIDET` (código de cidade do endereço de entrega) de todos os clientes cujo
     `RECEPET` (CEP de entrega) caia na mesma faixa (`acertacep.prg:84-105`).
- Todas as alterações são registradas em log textual por CEP individual, incluindo o código anterior, o
  novo código, o usuário e o programa (`logtxt(...,'acertacep')`, `acertacep.prg:44,72`).
- Existe checagem dupla de fluxo Oracle-vs-DBF (`IsTableOracle("scaddne")`, `IsTableOracle("scadgere")`)
  em cada etapa — evidência de que, no momento da última alteração registrada no código, a migração de
  `SCADDNE`/`SCADGERE` para Oracle estava em andamento e ambos os caminhos precisavam coexistir
  (comentários `IN90946877 - Migracao SCADDNE - FabioADL 05/04/2022` e
  `RFS36907 SP14 - Migracao Oracle (SCADGERE) - FabioADL 02/06/2020`).

## Importação em lote do arquivo dos Correios (`atu_basedne.prg`)

Processo de atualização periódica da base DNE local a partir de um arquivo fornecido pelos Correios:

- **Origem do arquivo**: um DBF já convertido/indexado, esperado no caminho fixo `/home4/basedne/`
  (valor default do campo de tela, mas editável), com nome default `atu_dne.dbf`
  (`atu_basedne.prg:21-25`). Isso indica que o arquivo bruto dos Correios (provavelmente em formato
  texto fixo do DNE) já passa por uma conversão prévia para DBF **fora** desta rotina, antes de chegar
  aqui — o conversor em si não está entre os arquivos analisados. **[INFERÊNCIA]** quanto à origem
  exata do arquivo (download do site dos Correios vs. arquivo enviado por e-mail/FTP pela transportadora
  responsável pela licença do DNE); o código não revela a origem, apenas o caminho local esperado.
- **Frequência**: não há agendamento automático nesta rotina — é executada manualmente por um operador,
  que informa caminho e nome do arquivo e confirma a operação (`"CONFIRMA A ATUALIZACAO DOS NOVOS
  CEP'S ?"`, `atu_basedne.prg:40`). **[INFERÊNCIA]**: não foi encontrada evidência de um job agendado
  chamando esta função; a cadência real de atualização (mensal/trimestral, alinhada ao ciclo de
  atualização do DNE dos Correios) não é determinável pelo código.
- **Backup de segurança opcional antes de atualizar**: pergunta
  > **"Deseja realizar uma COPIA DE SEGURANCA da Base DNE antes de iniciar esta atualizacao?"**
  Se sim, gera uma cópia com nome `dne_AAAAMMDD_HHMMSS.dbf` — via `Query(...INTO tmpdne...)` se já em
  Oracle, ou via `COPY FILE` do `.dbf` físico caso ainda em DBF (`atu_basedne.prg:44-55`).
- **Processamento**: o arquivo novo é indexado por CEP (`Index on CEP to Ind_NewArq`) e percorrido
  registro a registro. Para cada CEP do arquivo novo que **ainda não existe** na `SCADDNE` local
  (`!SCADDNE->(dbSetOrder(1), dbSeek(NewArq->CEP))`), o registro é **inserido** (nunca atualizado — CEPs
  já existentes na base local são ignorados/pulados silenciosamente, `atu_basedne.prg:79-462`).
- **Extração do tipo de logradouro**: o tipo de logradouro do arquivo dos Correios vem abreviado dentro
  do campo `LOGABR` (ex.: "R " para Rua); a rotina extrai apenas os caracteres até o primeiro espaço,
  em maiúsculas, como `TIPO_LOGR` (`atu_basedne.prg:85-94`).
- **Determinação do `DCOD` do novo CEP**: depois de inserir o registro (com `DCOD` ainda vazio), tenta
  achar a cidade correspondente cruzando `SDOMFISC`/`SCADCID` pela faixa de CEP (`BETWEEN
  d.dcepini AND d.dcepfim`), e então decide o código de cidade a gravar seguindo esta ordem de
  prioridade (idêntica nos dois ramos Oracle/DBF):
  1. Lista hardcoded de ~60 exceções cidade+UF → `DCOD` (ver seção dedicada acima);
  2. Cache do último `(cidade, UF)` processado com sucesso na mesma execução (otimização para CEPs
     sequenciais da mesma cidade);
  3. Casamento direto de nome da cidade + UF entre o registro novo e o retorno da consulta a
     `SDOMFISC`+`SCADCID`.
  Se nenhuma dessas bater, o `DCOD` fica **zerado** e o registro é gravado mesmo assim, sem alerta
  bloqueante (`atu_basedne.prg:266-278`) — ficando pendente de correção posterior pela rotina
  `atualizadne.prg`.
- Tela exibe, durante a importação, a comparação entre o que o arquivo dos Correios diz e o que o GAN
  já tem cadastrado para a mesma faixa de CEP:
  > **"No GAN este CEP esta' para: {cidade} - {UF}"** (`atu_basedne.prg:115`, `286`).

## Reconciliação de CEPs sem código de cidade (`atualizadne.prg`)

Rotina de correção que varre toda a `SCADDNE` em busca de registros com `DCOD` nulo ou zero (no ramo
Oracle, filtro explícito `WHERE dcod IS NULL OR dcod = 0`, `atualizadne.prg:17`) e tenta resolver o
código de cidade correto:

- No ramo Oracle, a busca casa por CEP (5 primeiros dígitos) dentro da faixa `SDOMFISC` **e** por nome
  de cidade/UF exatamente iguais ao já gravado na `SCADDNE` (`atualizadne.prg:23-29`); ao encontrar,
  grava direto sem perguntar confirmação, e loga em `Logtxt(...,"altcoddne")`
  (`atualizadne.prg:36-41`).
- No ramo DBF (código mais antigo), a lógica é mais cautelosa: só grava automaticamente o `DCOD` quando
  o nome da cidade e a UF gravados na `SCADDNE` são **idênticos** aos da `SCADCID` apontada pela faixa
  `SDOMFISC` (`atualizadne.prg:77-91`, comentário do autor: `"Cidade+UF estao identicos, portanto grava
  automaticamente o DCOD na Base DNE."`). Quando a cidade **difere** entre `SCADDNE` e `SCADCID`
  (mesmo caindo na mesma faixa fiscal), o bloco correspondente está **comentado/desativado**
  (`atualizadne.prg:93-112`) — o comentário do autor mostra que a rotina originalmente perguntava ao
  operador se queria forçar a gravação mesmo com nomes diferentes (`"DESEJA GRAVAR NA BASE DNE O
  CODIGO ... ?"`), mas essa confirmação interativa foi desativada, deixando esses casos divergentes
  **sem correção automática** — permanecem com `DCOD` zerado até intervenção manual futura.
- Ao final, sempre relata o total de alterações feitas:
  > **"Total de Alteracoes: {nCount}"** (`atualizadne.prg:130`).

## Correção pontual de CEP em um pedido específico (`cor_cepped.prg`)

Rotina de suporte, restrita por grupo de acesso (ver seção de controle de acesso abaixo), usada quando
o CEP de entrega de um pedido específico está incorreto:

- Exige um CEP correto que **precise existir** na `SCADDNE` (`Valid scaddne->(DbSeek(...))`,
  `cor_cepped.prg:38`) — não permite gravar um CEP fora da base DNE.
- Exige também o número do pedido no formato `E.FL.NNNNNNN` (empresa.filial.pedido); antes de aplicar a
  correção, mostra o endereço resultante da `SCADDNE` para confirmação explícita:
  > **"Confirma Alteracao de CEP Para o Endereco Abaixo ? ; CEP: ...; Logradouro: ...; Endereco: ...; Bairro: ...; Cidade: ...; Estado: ..."**
  (`cor_cepped.prg:49-53`).
- Trata o caso de **remessa múltipla** (`Fcarped->cmultrem`): se o pedido é uma remessa múltipla (um
  pedido com vários presenteados/destinatários), pede explicitamente o código do cliente presenteado
  a corrigir, em vez de assumir o cliente titular do pedido (`cor_cepped.prg:64-70`).
- Se o pedido não é encontrado: **"Pedido Nao Encontrado: {pedido}"** (`cor_cepped.prg:78`).
- Ao corrigir, **zera número e complemento** do endereço de entrega em `SCADGER`
  (`RNUMEROET`/`RCOMPLEMET` viram espaços em branco) — mesma regra de segurança de "não herdar número
  de outro logradouro" vista em `TelaCEP` (`cor_cepped.prg:88-92`).
- Propaga a mesma correção (tipo de logradouro, logradouro, número, complemento zerados, `RECIDET`
  herdado de `SCADGER->RCIDET`) para o registro correspondente em `SCADGERE`
  (`cor_cepped.prg:105-114`).
- Se o cliente não é localizado em `SCADGER` ou em `SCADGERE`, mensagens específicas:
  > **"Codigo de Cliente ( {código} ) Nao Localizado no Scadger"** (`cor_cepped.prg:99`)
  > **"Codigo de Cliente ( {código} ) Nao Localizado no Scadgere"** (`cor_cepped.prg:116`)
- Antes e depois de gravar em `SCADGER`, chama `SalvaClienteWCS("S"/"G", ...)` — ou seja, **toda
  correção manual de CEP dispara sincronização para o WCS/e-commerce** (ver seção de integração).
- Também grava a alteração no histórico do pedido via `log_ped("COR_CEPPED", ...)`
  (`cor_cepped.prg:75`).

## Exceção deliberada de endereço "livre" sem validação de CEP (`dne_excecao.prg`)

Esta é a regra de negócio mais atípica do domínio: uma rotina para permitir gravar um endereço de
cliente **sem** vinculá-lo à base DNE, quando o operador de cadastro julga necessário. O próprio
programa avisa isso ao operador antes de deixá-lo prosseguir:

> **"ROTINA PARA ALTERACAO NOS ENDERECOS DO CLIENTE"**
> **"ATENCAO! Esta rotina ira alterar os enderecos do cliente, limpando TODOS OS CAMPOS baseados na Base DNE."**
> **"Os enderecos aqui digitados serao impressos na Nota Fiscal, sem qualquer consistencia de CEP."**
(`dne_excecao.prg:29-34`, texto literal, com confirmação obrigatória "Deseja realmente prosseguir?").

Fluxo:
- Restrita a usuários dos grupos `_DESENV`, `_SUPORTE` ou `_CADASTRO` (regra `Regua`), bloqueando com
  > **"Caro(a) {usuario} Esse Acesso e restrito ao Depto.Cadastro."**
  se o usuário não pertencer a nenhum desses grupos (`dne_excecao.prg:18-21`) — mesma checagem usada em
  `cor_cepped.prg:23-26`.
- Apesar do aviso de "endereço livre sem consistência de CEP", o fluxo **ainda pede um CEP novo** e
  **ainda exige que ele exista na `SCADDNE`** (`abredbf("scaddne")` seguido de
  `If !scaddne->(DbSeek(...))` → **"Cep nao localizado na base scaddne"**, `dne_excecao.prg:116-122`) —
  ou seja, a "exceção" não é dispensar o CEP da base DNE, e sim permitir que **número e complemento**
  sejam digitados livremente pelo operador de cadastro (campos que a tela `TelaCEP` normal deixaria
  bloqueados/derivados), e principalmente permitir **sobrescrever os três blocos de endereço
  simultaneamente** (principal, cobrança e entrega, todos os campos `R*`, `R*CB`, `R*ET` de uma vez,
  `dne_excecao.prg:156-176`) — nas telas normais, cada bloco é editado separadamente.
- Todo o processo é fortemente logado, com um bloco de log textual "antes" e "depois" completo
  (nome, código do cliente, endereço/cidade/bairro/CEP anteriores e novos, usuário completo com nome
  real via `GANSENHA`) gravado em `LogTxt(...,"dne_excecao")` (`dne_excecao.prg:70-150,179,217-218`) —
  evidenciando que esta é uma rotina sensível, tratada como excepcional e auditável linha a linha.
- Assim como em `cor_cepped.prg`, chama `SalvaClienteWCS("S"/"G", ...)` em volta da gravação de
  `SCADGER`, propagando a alteração para o WCS.
- Propaga a mesma alteração para todos os registros de `SCADGERE` do cliente cujo `RECEPET` seja igual
  ao CEP anterior (`cCEPOld`) — no ramo Oracle via `UPDATE` direto, no ramo DBF via laço com
  `DbSeek`/`DbSkip` (`dne_excecao.prg:182-214`).

## Integração automática com a API dos Correios — cadastro de CEP inexistente (extensão recente)

Um conjunto de funções recentes em `ganlib6.prg` (comentários datados de maio/junho de 2026, referência
de demanda `DMND0002095`) implementa uma automação que **substitui parcialmente** o processo manual
antigo (ir ao site dos Correios e digitar via `cad_scaddne`): quando um CEP não é encontrado na
`SCADDNE` durante a tela `TelaCEP` (parâmetro `lBuscaCorreios = .T.`), o sistema consulta uma API dos
Correios via fila de mensageria (MQ) e cadastra automaticamente o resultado nas tabelas `SCADIBGE`,
`SCADCID` e `SCADDNE`.

### Consulta à API (`ConsultaCEP_Correios`, `ganlib6.prg:19782-19901`)
- Exige CEP com exatamente 8 dígitos (`SoNumero`); caso contrário retorna `NIL` sem tentar a consulta
  (`ganlib6.prg:19798-19800`).
- Monta uma mensagem JSON e a envia via `MQPUT()` (fila de integração MQ) para o endpoint lógico
  `"/cep/v2/enderecos/{cep}"`, método `GET`, com metadados de fila/marca vindos de parâmetros de sistema
  (`Regua("_POSTAGE_CARD_API")`, `Regua("_FILA_CORREIOS_MQ")`) (`ganlib6.prg:19804-19821`).
- Em ambiente que **não** é produção, e se existir um arquivo local `consulta_cep_correios.json`, a
  função **usa esse arquivo como mock da resposta** em vez de chamar a fila de verdade
  (`ganlib6.prg:19818-19819`) — mecanismo de teste/homologação sem depender da API real.
- Toda consulta (sucesso ou erro) é registrada na tabela `LOG_MENSAGEM_MQ` (Oracle), com status `"S"`
  (sucesso) ou `"E"` (erro) e a mensagem de erro devolvida pela API, quando houver
  (`ganlib6.prg:19827-19898`).
- Em caso de sucesso, monta um hash com os campos: `cep`, `uf`, `numeroLocalidade`, `localidade`,
  `localidadeSuperior`, `logradouro`, `abreviatura`, `tipoLogradouro`, `nomeLogradouro`, `bairro`,
  `codigoIbge`, `tipoCEP`, `cepUnidadeOperacional` (`ganlib6.prg:19851-19863`).

### Orquestração (`ProcessaCEP_Invalido`, `ganlib6.prg:19912-19939`)
- Só prossegue se o CEP tiver 8 dígitos após normalização; chama `ConsultaCEP_Correios` e, se houver
  retorno, delega o cadastro a `CadastraCEP_Tabelas`. Qualquer exceção é engolida e tratada como
  insucesso (`.F.`) (`ganlib6.prg:19927-19936`).

### Cadastro condicionado ao `tipoCEP` retornado pelos Correios (`CadastraCEP_Tabelas`, `ganlib6.prg:19951-20125`)
A API dos Correios classifica cada CEP num "tipo" que determina como os campos devem ser interpretados
(comentário do próprio código, `ganlib6.prg:19995-20001`); a rotina implementa uma regra distinta por
tipo:
- **Tipo 1 — Localidade**: CEP de um município inteiro (sem logradouro associado); todos os campos de
  logradouro/complemento/tipo/bairro são gravados em branco (`ganlib6.prg:20003-20009`).
- **Tipo 2 — Logradouro**: caso "normal", todos os campos vêm preenchidos pela API — logradouro tratado
  por `TrataLogradouro_CEP`, tipo de logradouro extraído da abreviatura por `ExtraiTipoLogradouro`, e
  bairro truncado em 35 caracteres (`ganlib6.prg:20010-20015`).
- **Tipo 4 — Caixa Postal Comunitária**: regra especial — a cidade do cadastro usa
  `localidadeSuperior` (não `localidade`) quando disponível (`ganlib6.prg:19989-19993`); o tipo de
  logradouro é a primeira palavra do logradouro bruto retornado, buscada na tabela `DNE_ABREV` via
  `BuscaAbrevDNE`; o logradouro gravado é o restante da string sem essa primeira palavra, truncado em
  40 caracteres; e o código IBGE é obtido **numa segunda chamada à API**, usando o campo
  `cepUnidadeOperacional` retornado na primeira consulta — ou seja, o CEP da caixa postal e o CEP da
  "unidade operacional" responsável por ela podem ser códigos IBGE diferentes, e o sistema busca o
  IBGE correto na unidade operacional, não na caixa postal em si (`ganlib6.prg:20017-20043`).
- **Tipo 5 — Grande Usuário**: sem abreviatura fornecida pela API; o tipo de logradouro é extraído da
  primeira palavra do próprio `logradouro` (não da `abreviatura`, que nesse tipo vem vazia) e então
  normalizado contra `DNE_ABREV` (`ganlib6.prg:20045-20054`).
- **Tipo 6 — Unidade Operacional dos Correios**: usa diretamente o campo `tipoLogradouro` da API (que
  já vem por extenso, ex. "Rua"), normalizado contra `DNE_ABREV` (`ganlib6.prg:20056-20065`).
- **Qualquer outro tipo (inclusive tipo 3)**: tratado como **não suportado para cadastro automático**;
  a função marca `cMotivo := "TIPO_CEP"`, registra o erro `"CEP tipoCEP={N} nao suportado para cadastro
  automatico"` e retorna falha (`ganlib6.prg:20067-20072`) — é esse motivo que a tela `TelaCEP` traduz
  para o usuário como **"CEP {cep} promocional, invalido para uso em logradouro (tipo nao permitido)."**
  (o comentário da tela chama tipo 3 de "promocional", `ganlib2.prg:74741-74744`).
- Gravação nas três tabelas, dentro de uma transação Oracle explícita (`BeginTransaction`/
  `EndTransaction`) com rollback em caso de exceção (`ganlib6.prg:20079-20122`):
  1. `SCADIBGE` — `MERGE` (upsert) por `CODIGO`, gravando nome da cidade e UF, apenas se
     `codigoIbge` foi obtido;
  2. `SCADCID` — procura cidade existente por nome+UF (`UPPER(DCID)=? AND UPPER(DUF)=?`); se não
     existir, **gera um novo `DCOD`** via sequence Oracle `SCADCID_SQ` e insere a cidade
     (`ganlib6.prg:20092-20103`) — isto é, **o cadastro automático de CEP pode criar cidades novas em
     `SCADCID` sem qualquer intervenção humana**, algo que nas rotinas manuais (`cad_scaddne.prg`)
     sempre exigia que a cidade já existisse previamente;
  3. `SCADDNE` — `MERGE` (upsert) por `CEP`, gravando tipo de logradouro, logradouro, um novo campo
     `LOGRCOMPL` (logradouro completo/não truncado — campo que não constava no domínio de dados
     documentado anteriormente e que esta extensão introduz), bairro, cidade, UF e o `DCOD` resolvido
     no passo anterior.
- Qualquer falha de gravação é revertida por completo (rollback da transação) e o erro é reportado no
  array de saída `aErro` com a mensagem **"Erro ao cadastrar CEP nas tabelas: {descrição da exceção}"**
  (`ganlib6.prg:20117-20121`).

### Funções auxiliares de normalização de logradouro
- `ExtraiTipoLogradouro(cAbreviatura)` (`ganlib6.prg:20136-20158`): extrai a primeira palavra (até o
  primeiro espaço) de uma string de abreviatura, maiusculiza e remove acentos; se não houver espaço,
  usa a própria string truncada em 10 caracteres.
- `BuscaAbrevDNE(cTipo)` (`ganlib6.prg:20172-20199`): normaliza e tenta casar o tipo de logradouro
  informado contra a tabela `DNE_ABREV`, primeiro por igualdade exata de `ABREV`, depois por `LIKE`
  contra o início de `DESCRICAO`; se nenhuma bater, usa o próprio valor normalizado truncado em 10
  caracteres como fallback — ou seja, **a tabela `DNE_ABREV` nem sempre é respeitada estritamente**; o
  sistema aceita um tipo de logradouro "inventado" (truncado) quando não encontra correspondência.
- `TrataLogradouro_CEP(hDadosCEP)` (`ganlib6.prg:20210-20258`): decide qual campo usar como
  "logradouro" final (limite de 40 caracteres) numa ordem de prioridade: (1) `nomeLogradouro` se couber
  em 40 caracteres; (2) senão, `abreviatura` sem a primeira palavra (removendo o prefixo de tipo), até
  40 caracteres; (3) senão, o próprio `nomeLogradouro` truncado; (4) por fim, o campo genérico
  `logradouro` truncado. O resultado final é sempre maiusculizado e sem acentos.

## Integração com WCS / e-commerce (`cor_dne_wcs.prg`, `SalvaClienteWCS`, `altcliente_wcs`)

- **`SalvaClienteWCS(cTipo, @aDadosAntesWCS)`** (`libintegra.prg:655-677`) é o "hook" chamado ao redor
  de qualquer gravação de endereço em `SCADGER` nas rotinas deste domínio (`cor_cepped.prg`,
  `dne_excecao.prg`, `ValidaCEPEntr`, `IgualaEndEntr`): chamado com `"S"` **antes** da gravação, captura
  uma cópia (`SCATTER`) de todos os campos atuais do registro `SCADGER`; chamado com `"G"` **depois**,
  compara (`DadosAlterados`) o snapshot anterior com o estado atual e, se algo mudou, dispara
  `altcliente_wcs(scadger->rcod)`.
- **`altcliente_wcs(vrcod, lFecha)`** (`libintegra.prg:326-396`) só executa se a regra de sistema
  `_GAN2CRMCLIENTE` estiver com valor contendo `"ATIVO"` (`libintegra.prg:340`) — ou seja, essa
  sincronização pode ser **desligada globalmente** por parâmetro de sistema. Quando ativa, abre uma
  conexão MQ, monta uma string com os dados do cliente (`WCS_Monta_String_Cliente`, que inclui
  cidade/UF via `SCADCID`, endereço de cobrança, etc.) e envia essa string pela fila MQ
  (`WCS_Envia_MQ_Cliente`) para o sistema WCS/CRM. Se a conexão MQ falhar e a regra `_RELAT` estiver
  ativa dentro de `_GAN2CRMCLIENTE`, grava um arquivo de erro local com o texto da falha
  (`libintegra.prg:378-385`). Em suma: **toda alteração de endereço de um cliente no GAN é replicada de
  forma assíncrona (fila MQ) para o WCS/e-commerce**, condicionada a essa flag de sistema.
- **`cor_dne_wcs.prg`** (`Function Main()`) é um job de conciliação em lote — não uma tela interativa —
  que varre pedidos do site (`tefsite`) e boletos (`retbolbrad`) já sinalizados com a observação exata
  **"Endereco de entrega (scadgere) esta diferente da base DNE do pedido."** (comparação literal de
  string, `cor_dne_wcs.prg:138`) — ou seja, esse job **não decide sozinho** que há divergência; ele
  consome uma flag/observação gravada por outro processo (não incluído neste escopo de arquivos) que já
  identificou a inconsistência entre o endereço recebido do site (`SCADGERE`) e o endereço "correto"
  segundo a base DNE local.
  - Para cada pedido sinalizado, busca o endereço atualmente gravado em `SCADGERE->RELOGR` e o
    logradouro "correto" segundo a `SCADDNE` (buscando pelo CEP de entrega, `SCADGERE->RECEPET`).
  - Se ambos existem e a flag `lAtualizar` (constante `.T.` no código atual, com comentário do autor
    `"remover para efetivar o corretor"` — indicando que a flag foi deixada helper de segurança para
    poder desativar rapidamente a correção automática caso necessário) estiver ligada, **sobrescreve**
    `SCADGERE->RELOGR` com o logradouro da `SCADDNE` (`cor_dne_wcs.prg:186-189`) — corrigindo
    unilateralmente o endereço do pedido para bater com a base DNE, sem intervenção humana por pedido.
  - Há um trecho inteiro de comparação palavra-a-palavra entre o endereço recebido e o da DNE
    (contagem de `nPalavrasDiferentes` para decidir se a correção automática deveria ou não ser
    aplicada) que está **comentado/desativado** no código atual (`cor_dne_wcs.prg:164-184`) — evidência
    de que a lógica de correção já foi mais conservadora (só corrigia se poucas palavras divergissem) e
    foi simplificada para corrigir sempre que o CEP existir na `SCADDNE`, independentemente do grau de
    divergência textual.
  - Para pedidos pagos por boleto Bradesco (`retbolbrad`) cujo endereço foi corrigido, adiciona o
    arquivo do boleto a uma lista para **reprocessamento** (`procRetBoleto`) ao final da rotina
    (`cor_dne_wcs.prg:190-196,228-230`) — ou seja, corrigir o endereço pode exigir reemitir/reprocessar
    o boleto associado.
  - Ao final, gera um CSV de auditoria (`pedidos_wcs_com_divergencia_de_endereco_AAAAMMDD_HHMMSS.csv`)
    listando todos os pedidos tratados (pedido do site, pedido GAN, cliente, valor, CEP, endereço
    recebido vs. considerado, histórico da observação original) e envia por e-mail com o assunto
    **"Pedidos WCS com inconsistencia de endereco"** para uma lista fixa de destinatários (um endereço
    pessoal `cleberll@br.ibm.com` sempre, e `caixaecommerce@fastshop.com.br` apenas se o ambiente for
    de produção, `cor_dne_wcs.prg:235-241`).
  - Protegido contra execução concorrente: se um processo `"cor_dne_wcs.xhb"` já estiver rodando, a
    rotina simplesmente retorna sem fazer nada (`cor_dne_wcs.prg:41-43`).
  - Ao final, registra a execução do job via `GravaJob("cor_dne_wcs")` (`cor_dne_wcs.prg:249`) — padrão
    de controle de jobs em lote do sistema (permite saber quando essa reconciliação rodou pela última
    vez). **[INFERÊNCIA]**: não há evidência no arquivo de que este job seja agendado automaticamente
    (cron/scheduler); pode ser disparado manualmente ou por um agendador externo não coberto neste
    escopo de arquivos.

## Controle de acesso comum às rotinas de correção de endereço

`cor_cepped.prg` e `dne_excecao.prg` compartilham a mesma checagem de autorização: o login do usuário
precisa constar em pelo menos uma das réguas de parâmetro `_DESENV`, `_SUPORTE` ou `_CADASTRO`
(`MyAt(AllTrim(sen_nome), regua("_DESENV")+regua("_SUPORTE")+regua("_CADASTRO"))`); caso contrário, a
rotina é bloqueada com a mensagem:
> **"Caro(a) {usuario} Esse Acesso e restrito ao Depto.Cadastro."**
(`cor_cepped.prg:23-26`, `dne_excecao.prg:18-21`, texto idêntico nos dois arquivos). `cad_scaddne.prg`
e `acertacep.prg`, por outro lado, **não** possuem essa checagem de grupo no código analisado — apenas
exigem login/senha de sistema (login do SO) e, no caso de `cad_scaddne.prg`, adicionalmente um login de
"solicitante" validado contra `GANSENHA` e um número de chamado, como controle de rastreabilidade
alternativo (não de autorização).

## Migração de DBF para Oracle (nota transversal)

Praticamente toda rotina deste domínio (`acertacep.prg`, `atu_basedne.prg`, `atualizadne.prg`,
`dne_excecao.prg`) contém um `IF IsTableOracle("scaddne"/"scadgere"/"sdomfisc") ... ELSE ... ENDIF`
bifurcando entre um caminho via `Query()`/SQL (Oracle) e um caminho via `DbSeek`/`DbSkip` direto em
arquivo `.dbf` local. Os comentários datados (`IN90946877 - Migracao SCADDNE - FabioADL 05/04/2022`,
`RFS36907 SP14 - Migracao Oracle (SCADGERE) - FabioADL 02/06/2020`) confirmam que essas tabelas
migraram de DBF para Oracle em datas diferentes e que o código foi mantido "bilíngue" durante a
transição. Para fins de reimplementação em Java (que presumivelmente falará direto com Oracle), a
lógica de negócio a preservar é a do ramo `IsTableOracle(...) = .T.` (bloco SQL), pois representa o
comportamento vigente mais recente; o ramo DBF documenta o comportamento histórico e ajuda a entender
por que certas regras existem (ex.: buscas sequenciais por faixa de CEP em vez de `BETWEEN` SQL), mas
não deve ser tomado como especificação alvo.

## Resumo de mensagens de erro/alerta literais deste domínio (para paridade de UX)

| Mensagem literal | Contexto/gatilho | Fonte |
|---|---|---|
| "CEP nao localizado! Consulte a Intranet e clique no link < Busca de CEP >  para encontrar o CEP correto." | `BuscaCEP` não encontra o CEP na `SCADDNE` | `ganlib2.prg:74591` |
| "Aguarde... Consultando CEP na base dos Correios..." | Tela de CEP, antes de chamar a API dos Correios | `ganlib2.prg:74737` |
| "CEP {cep} promocional, invalido para uso em logradouro (tipo nao permitido)." | API dos Correios retorna `tipoCEP` não suportado (ex. tipo 3) | `ganlib2.prg:74743` |
| "UF/Municipio informados diferem dos retornados pela consulta.^Entre em contato com a Equipe de Cadastro" | Divergência de cidade/CEP vs. Serasa, usuário fora do grupo `_cadastro` | `ganlib2.prg:74804` |
| "Codigo IBGE constante em nosso cadastro ..., difere do codigo IBGE retornado pelo Sintegra: ....^Contate a Equipe de Cadastro (Matriz)." | Divergência de IBGE vs. Sintegra em PJ | `ganlib2.prg:74823-74827` |
| "Codigo do municipio IBGE do CEP informado difere^daquele atualmente cadastrado" | Divergência de IBGE via CEP da Serasa | `ganlib2.prg:74852-74853` |
| "UF informada diferente da atualmente cadastrada.^Entre em contato com a Equipe de Cadastro" | Troca de UF no endereço de entrega | `ganlib2.prg:74880` |
| "Foi digitado algum caracter indevido no campo Tipo!" | Tipo de logradouro não existe em `DNE_ABREV` | `ganlib2.prg:75090` |
| "O campo NUMERO e' de preenchimento obrigatorio." | Número do endereço vazio | `ganlib2.prg:75103` |
| "E obrigatorio informar o tipo de moradia !" | Tipo de imóvel vazio | `ganlib2.prg:75107` |
| "Nao foi localizado a cidade com codigo {cod}." | `DCOD` da `SCADDNE` não existe em `SCADCID` | `ganlib2.prg:75097` |
| "Cidade nao cadastrada no GAN." | Cadastro manual de novo CEP, cidade+UF não existe em `SCADCID` | `cad_scaddne.prg:128` |
| "CEP ja existe na base DNE do GAN." | Cadastro manual de novo CEP já existente | `cad_scaddne.prg:125` |
| "Nao foi encontrado faixa de CEP para o CEP inserido." | Cidade sem faixa em `SDOMFISC` | `cad_scaddne.prg:122` |
| "CEP nao pertence a faixa de CEP dessa cidade" | CEP fora da faixa `DCEPINI`-`DCEPFIM` da cidade | `cad_scaddne.prg:119` |
| "CEP cadastrado com sucesso." | Novo CEP gravado manualmente | `cad_scaddne.prg:101` |
| "Cep nao localizado na base scaddne" | `dne_excecao`, CEP novo digitado não existe na DNE | `dne_excecao.prg:119` |
| "Pedido Nao Encontrado: {pedido}" | `cor_cepped`, pedido inexistente | `cor_cepped.prg:78` |
| "Codigo de Cliente ( {cod} ) Nao Localizado no Scadger" / "...no Scadgere" | `cor_cepped`, cliente não encontrado | `cor_cepped.prg:99,116` |
| "Caro(a) {usuario} Esse Acesso e restrito ao Depto.Cadastro." | Controle de acesso por grupo | `cor_cepped.prg:24`, `dne_excecao.prg:19` |
| "Os enderecos aqui digitados serao impressos na Nota Fiscal, sem qualquer consistencia de CEP." | Aviso de risco em `dne_excecao` | `dne_excecao.prg:34` |
| "Total de Alteracoes: {n}" | Fim de `atualizadne`, resumo de correções | `atualizadne.prg:130` |

## Pontos de atenção para reimplementação em Java

1. **Normalização de CEP**: sempre remover tudo que não for dígito antes de comparar/persistir
   (equivalente a `SoNumero`); nunca comparar strings com máscara de hífen contra strings sem máscara.
2. **`SCADDNE` como única fonte de verdade de "CEP válido"** para fins de cadastro de endereço — um CEP
   tecnicamente correto pelos Correios mas ausente da base local é tratado como inválido até ser
   importado/cadastrado.
3. **Regra de "CEP único" (`lCEPUnico`)**: quando `TIPO_LOGR` está vazio na base DNE, o logradouro deve
   ficar em aberto para digitação manual — não é um erro de dado, é uma classificação válida de CEP.
4. **Tabela de exceções hardcoded de Cidade+UF → DCOD** (a lista de ~60 cidades em `atu_basedne.prg`)
   deve ser migrada como dado de configuração (tabela ou arquivo), não recodificada como `if/else` em
   Java; ela existe para compensar falhas de casamento textual entre a base dos Correios e o cadastro
   de cidades do GAN.
5. **`SDOMFISC` (faixa de CEP por cidade) é uma fonte de verdade distinta de `SCADDNE`** e é usada tanto
   para validar inclusão de novos CEPs quanto para inferir o `DCOD` de CEPs sem cidade vinculada; as
   duas bases podem divergir e o sistema atual não resolve automaticamente todos os casos de divergência
   (ver `atualizadne.prg`, bloco de confirmação interativa desativado).
6. **Regras de bloqueio por perfil de acesso (`_cadastro`)** ao alterar CEP/UF/cidade de PJ com dados de
   Sintegra/Serasa divergentes precisam ser preservadas como regra de negócio explícita (não apenas
   validação de formulário) — envolve decisão fiscal (evitar mudança indevida de UF de destino).
7. **Zeragem de número/complemento ao trocar CEP** é uma regra de integridade repetida em três rotinas
   independentes (`TelaCEP`, `cor_cepped.prg`, `dne_excecao.prg`) — deve virar uma regra de domínio
   única e reaproveitável, não reimplementada três vezes.
8. **Cadastro automático via API dos Correios pode criar cidade nova em `SCADCID`** sem revisão humana
   quando o CEP não é encontrado — isso é uma mudança de comportamento relativamente recente (2026) em
   relação ao processo histórico (que sempre exigia cidade pré-existente); vale confirmar com o time de
   negócio se esse comportamento "criar cidade automaticamente" é intencional e deve ser preservado tal
   qual, dado o risco de duplicidade de cidades por pequenas variações de grafia devolvidas pela API.
9. **Toda alteração de endereço em `SCADGER` deve dialogar com a integração WCS** (`SalvaClienteWCS`/
   `altcliente_wcs`), sujeita a uma flag de sistema (`_GAN2CRMCLIENTE`) que pode desativá-la
   completamente — a reimplementação deve expor um ponto de extensão equivalente (ex. evento de domínio
   "endereço de cliente alterado"), não acoplar a sincronização diretamente ao código de gravação.
10. **`dne_excecao.prg` é uma via de escape institucionalizada e auditada** para gravar endereço "livre"
    (sem derivação automática pela DNE) — em uma reimplementação, deve continuar existindo como fluxo
    separado e fortemente logado/restrito por perfil, não removido nem escondido dentro do fluxo normal
    de cadastro de endereço.
