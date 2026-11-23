package coursework.obfuscator;

import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.Trees;

import java.net.URI;

/**
 * Данные одного разбираемого файла: деревья, текст и позиции узлов.
 */
record UnitContext(Trees trees, CompilationUnitTree unit, String text, URI file) {

    int start(Tree tree) {
        return (int) trees.getSourcePositions().getStartPosition(unit, tree);
    }

    int end(Tree tree) {
        return (int) trees.getSourcePositions().getEndPosition(unit, tree);
    }
}
