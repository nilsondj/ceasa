package br.com.fastshop.gan.diversos.correio.repository;

import br.com.fastshop.gan.diversos.correio.domain.ObjetoPostal;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ObjetoPostalRepository extends JpaRepository<ObjetoPostal, Long> {

    Optional<ObjetoPostal> findByNumeroSequencialAndFilialObjeto(Long numeroSequencial, String filialObjeto);

    Optional<ObjetoPostal> findFirstByFilialObjetoAndTipoAndNumeroDocumentoOrderByNumeroSequencialAsc(
            String filialObjeto, String tipo, Long numeroDocumento);

    List<ObjetoPostal> findByRomaneioAndFilial(Long romaneio, String filial);
}
