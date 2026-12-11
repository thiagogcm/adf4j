package dev.nthings.adf4j.ast;

/// Node types the ADF schema allows directly inside `tableCell` and `tableHeader`. {@link Adf}
/// accepts only these. A parsed document can hold any child. The interface limits node types
/// only, not marks, position, count or attributes.
public sealed interface TableCellContent extends AdfBlock
    permits BlockCard,
        Blockquote,
        BulletList,
        CodeBlock,
        DecisionList,
        EmbedCard,
        Extension,
        Heading,
        MediaGroup,
        MediaSingle,
        NestedExpand,
        OrderedList,
        Panel,
        Paragraph,
        Rule,
        TaskList {}
