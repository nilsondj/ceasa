package br.com.fastshop.gan.fiscalsaida.service;

import br.com.fastshop.gan.cadastros.domain.TipoPessoa;
import br.com.fastshop.gan.fiscalsaida.domain.ResultadoRetencaoIss;
import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.stereotype.Service;

/**
 * Retenção de ISS na fonte — equivalente a {@code PesqAliqISS(filial, tipoServ, cliente)}
 * (`ganlib2.prg:3206-3275`), consumida em {@code GeraNotaServ()}. Ver
 * docs-claude/business-rules/02d-nfse-rps-complementares.md, seção "Retenção de ISS na fonte".
 *
 * <p>A consulta em cascata (específica por cliente → genérica por origem/destino) da tabela
 * {@code ISS_RETIDO} é uma tabela de cadastro fiscal fora do escopo desta leva — recebida já
 * resolvida pelo chamador ({@code aliquotaRetidaCadastrada}).
 *
 * <p><b>Fora desta versão</b>: a regra adicional do layout ABRASF 2.01c (município do tomador
 * igual ao do prestador força o indicador calculado aqui; caso contrário força "não retido"
 * independente do cadastro) e a exceção de Pinhais (indicador `&lt;oper&gt;` invertido) — ambas
 * pertencem à montagem do XML por município, fora do escopo desta reescrita (ver README).
 */
@Service
public class RetencaoIssService {

    private static final BigDecimal CEM = new BigDecimal("100");

    /**
     * @param tipoServicoElegivelRetencao   régua {@code _ISS_IRR_RET} — só tipos de serviço
     *                                       nessa lista são avaliados para retenção
     * @param aliquotaRetidaCadastrada      {@code ISS_RETIDO}, já resolvida (específica ou
     *                                       genérica); {@code null} quando não há regra cadastrada
     */
    public ResultadoRetencaoIss aplicar(TipoPessoa tipoPessoa, boolean tipoServicoElegivelRetencao,
                                         BigDecimal aliquotaRetidaCadastrada, BigDecimal valorServico) {
        if (tipoPessoa == TipoPessoa.FISICA || !tipoServicoElegivelRetencao || aliquotaRetidaCadastrada == null) {
            return ResultadoRetencaoIss.criarSemRetencao();
        }
        BigDecimal valorRetido = valorServico.multiply(aliquotaRetidaCadastrada)
                .divide(CEM, 2, RoundingMode.HALF_UP);
        return ResultadoRetencaoIss.criarComRetencao(aliquotaRetidaCadastrada, valorRetido);
    }
}
