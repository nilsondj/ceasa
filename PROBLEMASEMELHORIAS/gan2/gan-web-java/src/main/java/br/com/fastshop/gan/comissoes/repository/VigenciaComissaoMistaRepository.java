package br.com.fastshop.gan.comissoes.repository;

import br.com.fastshop.gan.comissoes.domain.VigenciaComissaoMista;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.repository.query.Param;

public interface VigenciaComissaoMistaRepository extends JpaRepository<VigenciaComissaoMista, Long> {

    /** Ordenada da vigência mais recente para a mais antiga — quem chama pega o primeiro item
     *  (equivalente a "mais recente com data_inicio &lt;= data"), via {@code Pageable} para
     *  limitar a 1 registro sem depender de {@code ROWNUM}/{@code LIMIT} específico de dialeto. */
    @Query("SELECT v FROM VigenciaComissaoMista v WHERE v.dataInicio <= :data "
            + "AND (v.dataFim IS NULL OR v.dataFim >= :data) ORDER BY v.dataInicio DESC")
    List<VigenciaComissaoMista> buscarVigentesEm(@Param("data") LocalDate data, Pageable limite);
}
