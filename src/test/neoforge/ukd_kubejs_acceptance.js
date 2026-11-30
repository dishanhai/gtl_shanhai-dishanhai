// KubeJS 2101 for NeoForge selects the generated resource pack by stage.
ClientEvents.generateAssets('after_mods', event => {
    GuideDocuments.json(event, 'kubejs:uge_generated', 'en_us', {
        title: 'UGE NeoForge generated guide',
        content: [{type: 'paragraph', text: 'Generated knowledge'}]
    })
    GuideDocuments.patch(event, 'kubejs:uge_generated_patch', 'kubejs:uge_generated', 'en_us', {
        priority: 10,
        operations: [{op: 'append-markdown', markdown: '## Generated patch {#patch}\n\nNeoForge patch evidence.'}]
    })
    GuideDocuments.markdown(event, 'kubejs:uge_generated_markdown', 'en_us',
        '# Generated Markdown {#fixture}\n\n[Generated JSON](doc:kubejs:uge_generated#patch)')
    console.info('[UGE-NEOFORGE-QA] GENERATED')
})
