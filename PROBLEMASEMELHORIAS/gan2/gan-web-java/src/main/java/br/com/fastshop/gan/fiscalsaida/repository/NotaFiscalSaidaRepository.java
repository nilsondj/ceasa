package br.com.fastshop.gan.fiscalsaida.repository;

import br.com.fastshop.gan.fiscalsaida.domain.NotaFiscalSaida;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotaFiscalSaidaRepository extends JpaRepository<NotaFiscalSaida, Long> {

    Optional<NotaFiscalSaida> findByEmpresaAndFilialAndNumeroDocumentoAndSerie(
            Integer empresa, String filial, Long numeroDocumento, String serie);
}
