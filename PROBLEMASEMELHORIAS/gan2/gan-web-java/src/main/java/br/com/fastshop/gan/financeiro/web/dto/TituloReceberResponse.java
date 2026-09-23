package br.com.fastshop.gan.financeiro.web.dto;

import br.com.fastshop.gan.financeiro.domain.StatusCredito;
import br.com.fastshop.gan.financeiro.domain.TituloReceber;
import java.math.BigDecimal;
import java.time.LocalDate;

public record TituloReceberResponse(
        Long id,
        Integer empresa,
        String filial,
        String numeroDocumento,
        String serie,
        String tipoDocumento,
        String codigoCliente,
        String tabela,
        BigDecimal valor,
        BigDecimal valorPago,
        boolean baixado,
        LocalDate dataPagamento,
        StatusCredito status
) {
    public static TituloReceberResponse de(TituloReceber titulo, StatusCredito status) {
        return new TituloReceberResponse(titulo.getId(), titulo.getEmpresa(), titulo.getFilial(),
                titulo.getNumeroDocumento(), titulo.getSerie(), titulo.getTipoDocumento(), titulo.getCodigoCliente(),
                titulo.getTabela(), titulo.getValor(), titulo.getValorPago(), titulo.isBaixado(),
                titulo.getDataPagamento(), status);
    }
}
