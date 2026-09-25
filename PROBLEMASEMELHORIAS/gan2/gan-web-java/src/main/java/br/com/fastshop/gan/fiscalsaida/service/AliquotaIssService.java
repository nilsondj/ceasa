package br.com.fastshop.gan.fiscalsaida.service;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import java.math.BigDecimal;
import org.springframework.stereotype.Service;

/**
 * Alíquota de ISS para nota de serviço — fonte única de verdade recomendada pela própria Fase 2
 * no lugar dos **cinco caminhos divergentes** encontrados no legado. Ver
 * docs-claude/business-rules/02d-nfse-rps-complementares.md, seção "Cálculo de ISS" e ponto de
 * validação humana #1.
 *
 * <p><b>Correção estrutural (achado 🔴 confirmado)</b>: o legado resolve a alíquota de ISS por até
 * cinco caminhos com comportamentos de fallback diferentes e nunca reconciliados:
 * <ul>
 *   <li>{@code IdAliqISS()} — consulta {@code ALIQ_ISS}; se não encontrar, **retorna 5%
 *       silenciosamente** (comentário do próprio autor: {@code "Aliquota padrao no GAN"}), sem
 *       alertar ninguém (`ganlib4.prg:15895-15951`).</li>
 *   <li>{@code pegaISS()} — usa o campo legado {@code SCADCID->DAL_ISS} (alíquota fixa por
 *       cidade, sem diferenciar tipo de serviço) em vez de {@code ALIQ_ISS}, dependendo de data de
 *       corte/régua.</li>
 *   <li>{@code fValCadAliqIss()} — a única variante que **alerta explicitamente** quando não
 *       encontra parâmetro, mas só é usada pelo fluxo de geração de XML NFS-e.</li>
 *   <li>{@code retImpServ()} — usa **2% hardcoded** para garantia estendida/seguro, nunca
 *       consultando {@code ALIQ_ISS}.</li>
 *   <li>{@code cria_nfsrv()}/{@code GeraNfServ()} (caminho legado via Nota de Débito) — usa
 *       **5% hardcoded**, também sem consulta.</li>
 * </ul>
 * A própria Fase 2 recomenda "unificar em uma única fonte de verdade (ALIQ_ISS por município +
 * código de serviço) e eliminar os fallbacks silenciosos, substituindo-os por erro explícito de
 * configuração ausente". Esta classe é exatamente essa fonte única: {@link #resolver} nunca
 * inventa um percentual — se {@code ALIQ_ISS} não tem registro para a combinação, falha de forma
 * visível, replicando apenas o comportamento (já correto) de {@code fValCadAliqIss}, generalizado
 * para todos os fluxos.
 */
@Service
public class AliquotaIssService {

    /**
     * @param aliquotaCadastrada  {@code ALIQ_ISS} por município (IBGE) + código de serviço, já
     *                            resolvida pelo chamador; {@code null} quando não há registro
     * @throws RegraNegocioException quando não há alíquota cadastrada — mensagem literal do único
     *         caminho do legado que já falha de forma visível ({@code fValCadAliqIss})
     */
    public BigDecimal resolver(BigDecimal aliquotaCadastrada) {
        if (aliquotaCadastrada == null) {
            throw new RegraNegocioException("Faltam parametros para geracao de NFS na Tabela de Aliquotas de ISS");
        }
        return aliquotaCadastrada;
    }
}
