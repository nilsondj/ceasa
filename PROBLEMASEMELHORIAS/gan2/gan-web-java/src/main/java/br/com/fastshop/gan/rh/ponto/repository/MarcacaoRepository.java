package br.com.fastshop.gan.rh.ponto.repository;

import br.com.fastshop.gan.rh.ponto.domain.Marcacao;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MarcacaoRepository extends JpaRepository<Marcacao, Long> {

    Optional<Marcacao> findByCrachaAndDataAndHoraAndTipo(String cracha, LocalDate data, Integer hora, String tipo);

    List<Marcacao> findByCrachaAndDataAndDescartadaFalseOrderByHora(String cracha, LocalDate data);

    List<Marcacao> findByCrachaAndData(String cracha, LocalDate data);

    long deleteByDataLessThanEqual(LocalDate data);
}
