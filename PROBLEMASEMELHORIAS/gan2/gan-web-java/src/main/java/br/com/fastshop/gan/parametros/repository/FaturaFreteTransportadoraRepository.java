package br.com.fastshop.gan.parametros.repository;

import br.com.fastshop.gan.parametros.domain.FaturaFreteTransportadora;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FaturaFreteTransportadoraRepository extends JpaRepository<FaturaFreteTransportadora, Long> {

    List<FaturaFreteTransportadora> findByEmpresaAndFilialAndCodigoTransportadoraAndNumeroFatura(
            Integer empresa, String filial, String codigoTransportadora, Long numeroFatura);

    Optional<FaturaFreteTransportadora> findByEmpresaAndFilialAndCodigoTransportadoraAndNumeroFaturaAndSerie(
            Integer empresa, String filial, String codigoTransportadora, Long numeroFatura, String serie);
}
