package br.com.fastshop.gan.diversos.edifrete.repository;

import br.com.fastshop.gan.diversos.edifrete.domain.OcorrenciaArquivoFrete;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OcorrenciaArquivoFreteRepository extends JpaRepository<OcorrenciaArquivoFrete, Long> {

    List<OcorrenciaArquivoFrete> findByNumeroNfIn(List<String> numerosNf);
}
