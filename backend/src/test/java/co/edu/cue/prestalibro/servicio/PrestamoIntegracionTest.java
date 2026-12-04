// Parcial individual: el uso de IA está prohibido por las reglas del curso.
package co.edu.cue.prestalibro.servicio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import co.edu.cue.prestalibro.modelo.Estudiante;
import co.edu.cue.prestalibro.modelo.Libro;
import co.edu.cue.prestalibro.repositorio.EstudianteRepositorio;
import co.edu.cue.prestalibro.repositorio.LibroRepositorio;
import co.edu.cue.prestalibro.repositorio.PrestamoRepositorio;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

@DataJpaTest
@Import({PrestamoServicio.class, CalculadoraMulta.class})
class PrestamoIntegracionTest {

    @Autowired
    private PrestamoServicio servicio;

    @Autowired
    private EstudianteRepositorio estudiantes;

    @Autowired
    private LibroRepositorio libros;

    @Autowired
    private PrestamoRepositorio prestamos;

    @Test
    void prestarGuardaElPrestamoConFechaLimiteASieteDiasYDescuentaUnEjemplar() {
        Estudiante ana = crearEstudiante("Ana María Gómez");
        Libro tunel = crearLibro("El túnel", 2);

        DetallePrestamo prestamo = servicio.prestar(ana.getId(), tunel.getId(), LocalDate.of(2026, 12, 1));

        assertThat(prestamo.fechaLimite()).isEqualTo(LocalDate.of(2026, 12, 8));
        assertThat(prestamo.estado()).isEqualTo("ACTIVO");
        assertThat(prestamos.findById(prestamo.id())).isPresent();
        assertThat(libros.findById(tunel.getId()).orElseThrow().getEjemplaresDisponibles()).isEqualTo(1);
    }

    // 1.1 Límite de préstamos
    @Test
    void noPermiteCuartoPrestamo() {
        Estudiante estudiante = crearEstudiante("Estudiante Limite");
        Libro libro = crearLibro("Libro Limite", 5);
        LocalDate fecha = LocalDate.of(2026, 12, 1);
        servicio.prestar(estudiante.getId(), libro.getId(), fecha);
        servicio.prestar(estudiante.getId(), libro.getId(), fecha);
        servicio.prestar(estudiante.getId(), libro.getId(), fecha);

        assertThatThrownBy(() -> servicio.prestar(estudiante.getId(), libro.getId(), fecha))
                .isInstanceOf(OperacionNoPermitidaException.class)
                .hasMessage("El estudiante ya tiene 3 préstamos activos");
        assertThat(prestamos.countByEstudianteIdAndFechaDevolucionIsNull(estudiante.getId())).isEqualTo(3);
    }

    // 1.2 Multa y tope
    @Test
    void multaYTope() {
        Estudiante estudiante = crearEstudiante("Estudiante Multa");
        Libro libro = crearLibro("Libro Multa", 5);
        DetallePrestamo p1 = servicio.prestar(estudiante.getId(), libro.getId(), LocalDate.of(2026, 12, 1));
        DetallePrestamo p2 = servicio.prestar(estudiante.getId(), libro.getId(), LocalDate.of(2026, 12, 1));

        DetallePrestamo d1 = servicio.devolver(p1.id(), LocalDate.of(2026, 12, 11));
        DetallePrestamo d2 = servicio.devolver(p2.id(), LocalDate.of(2027, 1, 15));

        assertThat(d1.multa()).isEqualTo(3000);
        assertThat(d1.estado()).isEqualTo("DEVUELTO");
        assertThat(d2.multa()).isEqualTo(20000);
    }

    // 1.3 Devolver dos veces
    @Test
    void noPermiteDevolverDosVeces() {
        Estudiante estudiante = crearEstudiante("Estudiante Doble");
        Libro libro = crearLibro("Libro Doble", 2);
        DetallePrestamo p = servicio.prestar(estudiante.getId(), libro.getId(), LocalDate.of(2026, 12, 1));
        servicio.devolver(p.id(), LocalDate.of(2026, 12, 5));

        assertThatThrownBy(() -> servicio.devolver(p.id(), LocalDate.of(2026, 12, 20)))
                .isInstanceOf(OperacionNoPermitidaException.class)
                .hasMessage("El préstamo ya fue devuelto");
        assertThat(prestamos.findById(p.id()).orElseThrow().getFechaDevolucion())
                .isEqualTo(LocalDate.of(2026, 12, 5));
    }

    // 1.4 Caso libre: devolver el mismo día de la fecha límite no genera multa
    @Test
    void devolverElDiaLimiteSinMulta() {
        Estudiante estudiante = crearEstudiante("Estudiante Puntual");
        Libro libro = crearLibro("Libro Puntual", 1);
        DetallePrestamo p = servicio.prestar(estudiante.getId(), libro.getId(), LocalDate.of(2026, 12, 1));

        DetallePrestamo d = servicio.devolver(p.id(), LocalDate.of(2026, 12, 8));

        assertThat(d.multa()).isEqualTo(0);
        assertThat(d.estado()).isEqualTo("DEVUELTO");
    }

    private Estudiante crearEstudiante(String nombre) {
        return estudiantes.save(new Estudiante("cod-" + nombre, nombre));
    }

    private Libro crearLibro(String titulo, int ejemplares) {
        return libros.save(new Libro("isbn-" + titulo, titulo, "Autor de prueba", ejemplares));
    }
}