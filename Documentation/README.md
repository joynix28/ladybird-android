# Documentation

## Lagon, en français

| Page | Pour |
|---|---|
| [Où en est le projet](Android/Status.md) | Ce qui marche, ce qui reste, le journal |
| [Feuille de route](Android/Roadmap.md) | Ce qui est prévu, dans l’ordre |
| [Les fonctions](Android/Features.md) | Plus de mille fonctions de navigateur, et l’état de chacune |
| [L’application](Android/App.md) | Écrans, réglages, textes, et comment en ajouter |
| [Le moteur](Android/Engine.md) | Programmes, changements, reprise des corrections de Ladybird |
| [Comment tout se tient](Android/Architecture.md) | Ce qui relie l’application et le moteur |
| [Construire](Android/Building.md) | Avec GitHub Actions ou sur un ordinateur |
| [Publier](Android/Releasing.md) | Clé de signature, version, réglages gardés |
| [Sécurité](Android/Security.md) | Ce qui protège, comment c’est vérifié, ce qui manque |
| [D’où vient le code](Android/Origins.md) | Moteur, bibliothèques, licences |
| [Réutiliser Lagon](Android/Reusing.md) | Ce que demande la licence |

Une IA ou un développeur qui reprend le projet commence par [AGENTS.md](../AGENTS.md).

## The engine, in English

Written by the Ladybird developers about the engine that Lagon uses. Where a page speaks of an interface for computers, that part is not
here.

### Development

- [Code Policy](CodePolicy.md), [Coding Style](CodingStyle.md), [Common Patterns](Patterns.md)
- [Testing](Testing.md)
- [EventLoop](EventLoop.md), [Smart Pointers](SmartPointers.md), [Garbage Collection](GarbageCollection.md),
  [String Formatting](StringFormatting.md)
- [LibAllocator](LibAllocator.md), [Heap Partitioning](HeapPartitioning.md), [Allocation Tracing](AllocationTracing.md)

### From an address to a page

- [Process Architecture](ProcessArchitecture.md)
- [From Loading to Painting](LibWebFromLoadingToPainting.md)
- [Browsing Contexts and Navigables](BrowsingContextsAndNavigables.md)
- [LibWeb Code Style & Patterns](LibWebPatterns.md), [Wrapper Architecture](WrapperArchitecture.md)
- [How to Add a CSS Property](CSSProperties.md), [CSS Generated Files](CSSGeneratedFiles.md), [Style Engine](Style/StyleEngine.md)
- [How to Add an IDL File](AddNewIDLFile.md)
- [Media Pipeline Design](MediaPipelineDesign.md)
- [DevTools](DevTools.md), [Logging the Network](RequestServerWireLogging.md)
