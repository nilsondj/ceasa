package br.com.fastshop.gan.estoque.web.dto;

import br.com.fastshop.gan.estoque.domain.Estoque;
import java.math.BigDecimal;

public record EstoqueResponse(
        Long id,
        String sku,
        Integer empresaCodigo,
        String empresaFilial,
        BigDecimal quantidadeAtual,
        BigDecimal quantidadeReservada,
        BigDecimal quantidadeDisponivel,
        BigDecimal custoMedio
) {
    public static EstoqueResponse de(Estoque estoque) {
        return new EstoqueResponse(
                estoque.getId(),
                estoque.getProduto().getId().getSku(),
                estoque.getEmpresa().getId().getCodigo(),
                estoque.getEmpresa().getId().getFilial(),
                estoque.getQuantidadeAtual(),
                estoque.getQuantidadeReservada(),
                estoque.getQuantidadeDisponivel(),
                estoque.getCustoMedio()
        );
    }
}
