package br.com.fastshop.gan.comissoes.service;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.comissoes.domain.ReguaValor;
import br.com.fastshop.gan.comissoes.repository.ReguaValorRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Mecanismo transversal de parâmetros chave/lista-de-valores — equivalente a {@code Regua()}
 * (`gan_regua.prg:28-147`). Ver docs-claude/business-rules/05b-comissao-regua-extrato.md, seção
 * "O mecanismo Régua (GANREGUA)".
 *
 * <p><b>Correções e simplificações deliberadas em relação ao legado:</b>
 * <ul>
 *   <li>O legado, ao encontrar uma régua desconhecida num contexto interativo, exibe uma
 *       mensagem fatal e encerra a aplicação inteira ({@code close all} + {@code break},
 *       `gan_regua.prg:130-143`). Numa API web isso encerraria o processo para todos os usuários
 *       — aqui o "fail-fast" vira uma {@link RegraNegocioException} por requisição, preservando a
 *       intenção (não assumir valor vazio silenciosamente) sem derrubar o servidor.</li>
 *   <li>Não replica a tabela espelho {@code GREGUA} gravada em paralelo por convenção manual do
 *       time (ver `cria_regua_tabflife.prg`/`regua_libaltjurprod.prg`) — a Fase 2 já registra que
 *       sua necessidade precisa ser confirmada com o time antes de portar.</li>
 *   <li>As quatro "reguas virtuais" calculadas em código-fonte a partir de grupo de usuário
 *       ({@code _ASSCOML}, {@code _RUA}, {@code _GREGIONAL}, {@code _GGERALOPER} — que dependiam de
 *       {@code montagrp()}, não portada) viram constantes configuráveis
 *       ({@code gan.comissoes.regua.reguas-virtuais.*}) em vez de derivadas dinamicamente de grupo
 *       de usuário — perfis/grupos de acesso completos ainda não foram portados (mesma ressalva já
 *       registrada no módulo Cadastros sobre {@code GANSAFETY}/{@code GANSAFEMOD}).</li>
 *   <li>O cache em memória do legado não tem TTL por padrão (só é invalidado por escrita ou pela
 *       variante explícita {@code ReguaTimeOut}); aqui o TTL é opcional e configurável
 *       ({@code gan.comissoes.regua.cache-ttl-segundos}, 0 = sem expiração automática, replicando
 *       o comportamento padrão do legado).</li>
 * </ul>
 */
@Service
public class ReguaService {

    /** Réguas cujo valor concatenado não deve usar separador entre os itens — replica
     *  {@code ReguaEspecial()} (`gan_regua.prg:796-811`). */
    private static final Set<String> REGUAS_ESPECIAIS = Set.of(
            "_CDRJ", "_CDPE", "_CDSP", "_FILESTREG", "_TRSUF", "_ASSCOML", "_XTB", "_RUA", "_GREGIONAL");

    private static final String SEPARADOR_PADRAO = "_";

    private final ReguaValorRepository repository;
    private final long cacheTtlSegundos;
    private final Set<String> reguasVirtuaisConfiguradas;
    private final ConcurrentHashMap<String, CacheEntry> cache = new ConcurrentHashMap<>();

    public ReguaService(
            ReguaValorRepository repository,
            @Value("${gan.comissoes.regua.cache-ttl-segundos:0}") long cacheTtlSegundos,
            @Value("#{'${gan.comissoes.regua.reguas-virtuais.chaves:_ASSCOML,_RUA,_GREGIONAL,_GGERALOPER}'.split(',')}")
            List<String> reguasVirtuais) {
        this.repository = repository;
        this.cacheTtlSegundos = cacheTtlSegundos;
        this.reguasVirtuaisConfiguradas = Set.copyOf(reguasVirtuais);
    }

    /**
     * @return a lista bruta de valores da régua (equivalente a {@code Regua(chave, , .t.)})
     * @throws RegraNegocioException se a régua não estiver configurada (nem como registro em
     *         banco, nem como régua virtual) — réguas ausentes são erro de configuração, nunca
     *         "assume vazio e continua" (ver nota de correção acima)
     */
    public List<String> valores(String chave) {
        if (reguasVirtuaisConfiguradas.contains(chave)) {
            throw new RegraNegocioException(
                    "Régua '" + chave + "' é uma régua virtual derivada de grupo de usuário — "
                            + "use a configuração gan.comissoes.regua.reguas-virtuais diretamente, "
                            + "não há registro correspondente em banco");
        }
        CacheEntry entry = cache.get(chave);
        if (entry != null && !expirado(entry)) {
            return entry.valores();
        }
        List<String> valores = repository.findByChaveOrderById(chave).stream()
                .map(ReguaValor::getValor)
                .collect(Collectors.toList());
        if (valores.isEmpty()) {
            throw new RegraNegocioException("A regua " + chave + " nao esta cadastrada");
        }
        cache.put(chave, new CacheEntry(valores, Instant.now()));
        return valores;
    }

    /**
     * @return os valores concatenados num único texto — equivalente a {@code Regua(chave)} sem
     *         {@code lRetornaArray}: separador {@code "_"} por padrão, sem separador para as
     *         réguas especiais (ver {@link #REGUAS_ESPECIAIS})
     */
    public String concatenado(String chave) {
        String separador = REGUAS_ESPECIAIS.contains(chave) ? "" : SEPARADOR_PADRAO;
        return String.join(separador, valores(chave));
    }

    /** @return {@code true} se algum valor cadastrado na régua é prefixo de {@code codigo} —
     *          padrão onipresente no legado para "código de produto/serviço elegível". */
    public boolean prefixoNaRegua(String chave, String codigo) {
        if (codigo == null) {
            return false;
        }
        return valores(chave).stream().anyMatch(codigo::startsWith);
    }

    /** @return {@code true} se {@code valor} está entre os valores cadastrados na régua
     *          (comparação exata, não prefixo) — usado para listas de código de filial/tabela. */
    public boolean contemValor(String chave, String valor) {
        if (valor == null) {
            return false;
        }
        return valores(chave).contains(valor);
    }

    /** @return o único valor cadastrado na régua, convertido para {@link BigDecimal} — padrão
     *          usado para réguas que guardam um percentual/valor monetário de referência (ex.
     *          {@code _COMISGIAR}, {@code _COMISINT}, {@code _comis_nio}).
     * @throws RegraNegocioException se a régua tiver mais de um valor cadastrado ou o valor não
     *         for numérico */
    public BigDecimal valorNumericoUnico(String chave) {
        List<String> valores = valores(chave);
        if (valores.size() != 1) {
            throw new RegraNegocioException(
                    "Régua '" + chave + "' deveria ter exatamente um valor numérico, encontrou " + valores.size());
        }
        try {
            return new BigDecimal(valores.get(0).trim().replace(',', '.'));
        } catch (NumberFormatException e) {
            throw new RegraNegocioException("Régua '" + chave + "' nao contem um valor numerico valido: " + valores.get(0));
        }
    }

    /**
     * Substitui todos os valores de uma régua — equivalente a {@code F_Grava_Valor_Regua}
     * (`gan_regua.prg:831-875`), sem a gravação espelhada em {@code GREGUA}. Invalida o cache em
     * memória ao final, forçando releitura na próxima consulta.
     */
    @Transactional
    public void gravar(String chave, List<String> valores) {
        if (valores == null || valores.isEmpty()) {
            throw new RegraNegocioException("Régua '" + chave + "' precisa de ao menos um valor");
        }
        repository.deleteByChave(chave);
        valores.forEach(valor -> repository.save(new ReguaValor(chave, valor)));
        cache.remove(chave);
    }

    private boolean expirado(CacheEntry entry) {
        if (cacheTtlSegundos <= 0) {
            return false;
        }
        return Instant.now().isAfter(entry.carregadoEm().plusSeconds(cacheTtlSegundos));
    }

    private record CacheEntry(List<String> valores, Instant carregadoEm) {
    }
}
