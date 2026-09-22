package br.com.fastshop.gan.trocas.repository;

import br.com.fastshop.gan.trocas.domain.NumeroSerieTroca;
import br.com.fastshop.gan.trocas.domain.Troca;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NumeroSerieTrocaRepository extends JpaRepository<NumeroSerieTroca, Long> {

    List<NumeroSerieTroca> findByTroca(Troca troca);

    /**
     * Equivalente ao índice global {@code DCODPRO+DNRSERIE} do legado (ver
     * {@code FTROCAS_D} no data-model) — detecta se o mesmo número de série de produto já
     * está capturado em outra ficha ainda não finalizada, para impedir duplicidade/fraude.
     */
    @Query("""
            select case when count(n) > 0 then true else false end
            from NumeroSerieTroca n
            where n.codigoProduto = :codigoProduto
              and n.numeroSerie = :numeroSerie
              and n.troca.id <> :trocaId
              and n.troca.processoFinalizado = false
            """)
    boolean existsAtivoEmOutraFicha(@Param("codigoProduto") String codigoProduto,
                                     @Param("numeroSerie") String numeroSerie,
                                     @Param("trocaId") Long trocaId);
}
