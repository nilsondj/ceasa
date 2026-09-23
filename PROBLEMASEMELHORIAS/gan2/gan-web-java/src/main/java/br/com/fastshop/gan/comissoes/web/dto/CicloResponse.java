package br.com.fastshop.gan.comissoes.web.dto;

import br.com.fastshop.gan.comissoes.domain.CicloApuracaoComissao;
import java.time.LocalDate;

public record CicloResponse(LocalDate inicio, LocalDate fim) {

    public static CicloResponse de(CicloApuracaoComissao ciclo) {
        return new CicloResponse(ciclo.inicio(), ciclo.fim());
    }
}
