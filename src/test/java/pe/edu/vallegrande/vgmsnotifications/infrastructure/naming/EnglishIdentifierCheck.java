package pe.edu.vallegrande.vgmsnotifications.infrastructure.naming;

import com.sun.source.tree.ClassTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.JavacTask;
import com.sun.source.util.TreeScanner;
import com.sun.source.util.Trees;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import javax.tools.ToolProvider;

/**
 * Checks Java declarations, including local variables, using the JDK parser.
 * Legacy JSON/SQL names, comments and UI messages are literals, not identifiers.
 * The glossary prevents the historical naming violations from returning; it is
 * deliberately not a general natural-language classifier.
 */
public final class EnglishIdentifierCheck {
    private static final Set<String> LEGACY_WORDS = Set.of(
            "obtener", "enviar", "crear", "listar", "contar", "aprobar", "rechazar",
            "guardar", "revertir", "validar", "exigir", "normalizar", "registrar",
            "notificar", "resolver", "verificar", "calcular", "marcar", "subir",
            "llamar", "consultar", "mensaje", "canal", "tipo", "titulo", "cuerpo",
            "estado", "prioridad", "destinatario", "destinatarios", "nota", "foto",
            "motivo", "rechazo", "fecha", "falta", "faltas", "alumno", "alumnos",
            "estudiante", "nombre", "creador", "creado", "aprobado", "pendiente",
            "sede", "sedes", "llamante", "participante", "usuario", "padre", "hijo",
            "hijos", "apoderado", "gestion", "solicitud", "solicitado", "consulta",
            "conteo", "valor", "valores", "texto", "bandeja", "historial", "puerto",
            "asistencia", "docente", "dias", "limite", "vence", "hoy", "responde",
            "presente", "evidencia", "identidad", "propia", "participacion", "elegibilidad");

    private EnglishIdentifierCheck() {}

    public static void main(String[] args) throws Exception {
        var files = new ArrayList<Path>();
        if (args.length > 0) {
            files.addAll(Arrays.stream(args).map(Path::of).toList());
        } else {
            for (String root : List.of("src/main/java", "src/test/java")) {
                try (var paths = Files.walk(Path.of(root))) {
                    files.addAll(paths.filter(path -> path.toString().endsWith(".java")).sorted().toList());
                }
            }
        }
        var compiler = ToolProvider.getSystemJavaCompiler();
        if (compiler == null) throw new IllegalStateException("A full JDK 21 is required for identifier checks");
        var violations = new ArrayList<String>();
        try (var manager = compiler.getStandardFileManager(null, null, null)) {
            var task = (JavacTask) compiler.getTask(null, manager, null, List.of("-proc:none"), null,
                    manager.getJavaFileObjectsFromPaths(files));
            var positions = Trees.instance(task).getSourcePositions();
            for (var unit : task.parse()) {
                new TreeScanner<Void, Void>() {
                    private void check(String name, Tree node) {
                        var words = name.replaceAll("([a-z0-9])([A-Z])", "$1_$2")
                                .toLowerCase(Locale.ROOT).split("[^a-z]+");
                        if (Arrays.stream(words).anyMatch(LEGACY_WORDS::contains)) {
                            long position = positions.getStartPosition(unit, node);
                            violations.add(unit.getSourceFile().getName() + ":"
                                    + unit.getLineMap().getLineNumber(position) + " — " + name);
                        }
                    }

                    @Override
                    public Void visitClass(ClassTree node, Void unused) {
                        check(node.getSimpleName().toString(), node);
                        return super.visitClass(node, unused);
                    }

                    @Override
                    public Void visitMethod(MethodTree node, Void unused) {
                        check(node.getName().toString(), node);
                        return super.visitMethod(node, unused);
                    }

                    @Override
                    public Void visitVariable(VariableTree node, Void unused) {
                        check(node.getName().toString(), node);
                        return super.visitVariable(node, unused);
                    }
                }.scan(unit, null);
            }
        }
        if (!violations.isEmpty()) {
            violations.forEach(System.err::println);
            throw new IllegalStateException("GLOBAL-NAM-EN-001: " + violations.size() + " legacy identifiers found");
        }
        System.out.println("GLOBAL-NAM-EN-001: checked " + files.size() + " Java files; no legacy declarations found");
    }
}
