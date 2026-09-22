package br.com.fastshop.gan.trocas.repository;

import br.com.fastshop.gan.trocas.domain.DevolucaoParcial;
import java.math.BigDecimal;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DevolucaoParcialRepository extends JpaRepository<DevolucaoParcial, Long> {

    /**
     * Soma já devolvida de um produto para uma NF de venda específica — equivalente a
     * {@code SUM(frsdv->dvqte)} usado em {@code verif_s2()} (trocas.prg) para calcular o
     * saldo disponível para devolução.
     */
    @Query("""
            select coalesce(sum(d.quantidade), 0)
            from DevolucaoParcial d
            where d.nfVendaNumero = :numero
              and d.nfVendaSerie = :serie
              and d.nfVendaFilial = :filial
              and d.codigoProduto = :codigoProduto
            """)
    BigDecimal somaDevolvido(@Param("numero") String numero, @Param("serie") String serie,
                             @Param("filial") String filial, @Param("codigoProduto") String codigoProduto);
}
