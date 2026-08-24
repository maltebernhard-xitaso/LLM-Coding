outputPath = 'build'

inputPath = 'src/docs'

asciidoctorRequires = ['asciidoctor-diagram']

inputFiles = [
    [file: 'specs/prd.adoc',   formats: ['html5']],
    [file: 'specs/spec.adoc',  formats: ['html5']],
    [file: 'arc42/arc42.adoc', formats: ['html5']],
]

imageDirs = []
resourceDirs = []

taskInputsDirs = ["${inputPath}"]
taskInputsFiles = []

customTasks = []

microsite = [:]
microsite.with {
    contextPath    = ''
    title          = 'Leihgut'
    host           = 'https://localhost'
    siteFolder     = '../site'
    landingPage    = 'landingpage.gsp'
    logo           = ''
    colorPrimary     = ''
    colorPrimaryDark = ''
    colorLink        = ''
    colorInk         = ''
    colorBackground  = ''
    colorCard        = ''
    fontHeading = ''
    fontBody    = ''
    fontMono    = ''
    fontCssUrl  = ''
    menu = ['Leihgut': 'Leihgut', 'Architektur': 'Architektur']
    footerMail    = ''
    footerTwitter = ''
    footerSO      = ''
    footerGithub  = ''
    footerSlack   = ''
    footerText    = '<small class="text-white">built with <a href="https://doctoolchain.org">docToolchain</a></small>'
    issueUrl      = null
    issuesBaseUrl = null
    branch        = 'main'
    gitRepoUrl    = null
    rightColumnExtra = ''
    search        = ''
}
