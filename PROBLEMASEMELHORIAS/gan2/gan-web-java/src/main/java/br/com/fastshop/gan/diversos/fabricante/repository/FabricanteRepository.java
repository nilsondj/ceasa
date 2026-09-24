package br.com.fastshop.gan.diversos.fabricante.repository;

import br.com.fastshop.gan.diversos.fabricante.domain.Fabricante;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FabricanteRepository extends JpaRepository<Fabricante, String> {
}
