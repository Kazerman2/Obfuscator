package coursework.obfuscator;

import com.sun.source.tree.IdentifierTree;
import com.sun.source.tree.ImportTree;
import com.sun.source.tree.MemberReferenceTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreePathScanner;

import javax.lang.model.SourceVersion;
import javax.lang.model.element.Element;
import javax.lang.model.element.TypeElement;

/**
 * Третий проход: находит все места, где используются объявленные имена.
 */
final class ReferenceScanner extends TreePathScanner<Void, Void> {

    private final SymbolTable table;
    private final UnitContext context;

    ReferenceScanner(SymbolTable table, UnitContext context) {
        this.table = table;
        this.context = context;
    }

    // Простое имя: x, foo(), Person
    @Override
    public Void visitIdentifier(IdentifierTree node, Void unused) {
        String name = node.getName().toString();
        table.useName(name);
        Element element = context.trees().getElement(getCurrentPath());
        if (table.isDeclared(element)) {
            record(element, context.start(node), name);
        }
        return super.visitIdentifier(node, unused);
    }

    // Узлы, добавленные компилятором (например, new Level() для константы перечисления),
    // указывают на чужой текст, поэтому имя в этом месте проверяется
    private void record(Element element, int start, String name) {
        if (start >= 0 && context.text().startsWith(name, start)) {
            table.addOccurrence(context.file(), start, start + name.length(), element);
        }
    }

    // Имя после точки: person.name, list.size(), Outer.Inner
    @Override
    public Void visitMemberSelect(MemberSelectTree node, Void unused) {
        String name = node.getIdentifier().toString();
        table.useName(name);
        Element element = context.trees().getElement(getCurrentPath());
        if (table.isDeclared(element)) {
            record(element, context.end(node) - name.length(), name);
        }
        return super.visitMemberSelect(node, unused);
    }

    // Ссылка на метод: Person::getName
    @Override
    public Void visitMemberReference(MemberReferenceTree node, Void unused) {
        String name = node.getName().toString();
        Element element = context.trees().getElement(getCurrentPath());
        if (SourceVersion.isIdentifier(name) && table.isDeclared(element)) {
            record(element, context.end(node) - name.length(), name);
        }
        return super.visitMemberReference(node, unused);
    }

    // Статический импорт одного члена не может указывать на несколько новых имён,
    // поэтому такие члены сохраняют имя; класс в начале пути переименовывается как обычно
    @Override
    public Void visitImport(ImportTree node, Void unused) {
        if (node.isStatic() && node.getQualifiedIdentifier() instanceof MemberSelectTree select) {
            table.useName(select.getIdentifier().toString());
            TreePath selectPath = new TreePath(getCurrentPath(), select);
            Element owner = context.trees().getElement(new TreePath(selectPath, select.getExpression()));
            if (owner instanceof TypeElement type) {
                for (Element member : type.getEnclosedElements()) {
                    if (member.getSimpleName().contentEquals(select.getIdentifier())) {
                        table.pin(member);
                    }
                }
            }
            scan(select.getExpression(), unused);
            return null;
        }
        return super.visitImport(node, unused);
    }
}
