package br.com.fastshop.gan.comissoes.web.dto;

import br.com.fastshop.gan.comissoes.domain.ResultadoComissaoServico;
import java.math.BigDecimal;

public record ComisProdResponse(String regra, BigDecimal percentual, BigDecimal valorComissao) {

    public static ComisProdResponse de(ResultadoComissaoServico resultado) {
        return new ComisProdResponse(resultado.regra(), resultado.percentual(), resultado.valorComissao());
    }
}
