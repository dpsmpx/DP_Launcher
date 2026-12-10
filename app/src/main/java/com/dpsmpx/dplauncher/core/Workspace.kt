// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

enum class Orientation { PORTRAIT, LANDSCAPE }
enum class Collision { SWAP, APPEND_DISPLACED, SHIFT }
enum class Kind { APP, FOLDER, WEB, PINNED }
data class Entry(val id: String, val kind: Kind, val label: String, val parent: String,
                 val portrait: Int, val landscape: Int, val folderColor: Int = 0xff80cbc4.toInt(), val folderIcon: String? = null, val payload: String? = null, val publisher: String? = null, val folderModes:Int?=null, val unopened:Boolean=false, val folderSymbol:String?=null, val portraitPanel:FolderPanel?=null, val landscapePanel:FolderPanel?=null) {
    fun panel(o:Orientation)=if(o==Orientation.PORTRAIT)portraitPanel else landscapePanel
    fun withPanel(o:Orientation,value:FolderPanel?)=if(o==Orientation.PORTRAIT)copy(portraitPanel=value)else copy(landscapePanel=value)
    fun slot(o: Orientation) = if (o == Orientation.PORTRAIT) portrait else landscape
    fun at(o: Orientation, slot: Int) = if (o == Orientation.PORTRAIT) copy(portrait = slot) else copy(landscape = slot)
}
data class CatalogItem(val id: String, val label: String, val category: String?, val categoryKey: String? = null)
class Workspace {
    companion object {
        const val ROOT = "root"
        const val NEW = "system:new"
        const val ARCHIVE = "system:archive"
        const val MAX_SLOT=10000
        const val MAX_DEPTH=64
        fun newFolderId() = "folder:" + java.util.UUID.randomUUID()
    }
    private var entries = linkedMapOf<String, Entry>()
    private var removed = linkedMapOf<String, Entry>()
    var restoreReinstalled = true
    // Workspace mutations are confined to the owning thread. Cached immutable
    // projections share Entry instances; invalidate only after a committed mutation
    // or a visibility change, not for each character typed in search.
    // Structural index is independent of visibility preferences. Build lazily
    // and discard only when entries are replaced by a committed mutation.
    private var byParent:Map<String,List<Entry>>?=null
    private data class ChildKey(val parent:String,val orientation:Orientation,val visibleOnly:Boolean)
    // Access-ordered and bounded: browsing many folders cannot retain every projection.
    private val childCache=java.util.LinkedHashMap<ChildKey,List<Entry>>(64,0.75f,true)
    private data class RowsKey(val folder:String,val orientation:Orientation,val columns:Int)
    private val rowsCache=java.util.LinkedHashMap<RowsKey,List<FolderRow>>(8,0.75f,true)
    private var cachedRowCount=0
    private fun invalidateFolderProjections(){childCache.clear();rowsCache.clear();cachedRowCount=0}
    private var entrySnapshot:List<Entry>?=null
    private var deletedSnapshot:List<Entry>?=null
    private fun groupedEntries():Map<String,List<Entry>> =
        byParent ?: entries.values.groupBy{it.parent}.also{byParent=it}
    private var newHighlights:Set<String>?=null
    fun highlightsNew(id:String):Boolean{
        val highlights=newHighlights ?: buildSet{
            for(e in entries.values){
                if(e.kind!=Kind.APP||!e.unopened||!visible(e))continue
                add(e.id)
                var p=e.parent
                while(p!=ROOT&&add(p)){p=entries[p]?.parent ?: break}
            }
        }.also{newHighlights=it}
        return id in highlights
    }
    fun markOpened(id:String):Boolean{
        val e=entries[id] ?: return false
        if(e.kind!=Kind.APP||!e.unopened)return false
        return transaction{it[id]=e.copy(unopened=false);true}
    }
    private fun invalidateEntries(){
        newHighlights=null
        byParent=null
        invalidateFolderProjections()
        entrySnapshot=null
        invalidateSearch()
    }
    private var searchWithFolders:List<Entry>?=null
    private var searchWithoutFolders:List<Entry>?=null
    private fun invalidateSearch(){
        searchWithFolders=null
        searchWithoutFolders=null
    }
    var visibleProfileApps:Set<String> = emptySet()
        set(value){
            if(field==value)return
            field=java.util.Collections.unmodifiableSet(HashSet(value))
            newHighlights=null
            invalidateFolderProjections()
            invalidateSearch()
        }
    fun visible(e:Entry)=e.kind!=Kind.APP||!ProfileIdentity.secondary(e.id)||e.id in visibleProfileApps
    fun removedSnapshot():List<Entry> = deletedSnapshot ?: java.util.Collections.unmodifiableList(removed.values.toList()).also{deletedSnapshot=it}
    fun restoreRemoved(data:List<Entry>){
        removed=LinkedHashMap(data.filter{it.kind==Kind.APP&&it.id !in entries&&it.portrait>=0&&it.landscape>=0}.takeLast(4000).associateBy{it.id})
        deletedSnapshot=null
    }
    var showNew = true
        set(value){if(field!=value){field=value;invalidateFolderProjections()}}
    var locked = false
    var includeHidden = false
        set(value){
            if(field!=value){field=value;invalidateSearch()}
        }
    var collision = Collision.SWAP
    var initialized = false
        private set
    init {
        entries[NEW] = Entry(NEW, Kind.FOLDER, "New", ROOT, 0, 0)
        entries[ARCHIVE] = Entry(ARCHIVE, Kind.FOLDER, "Unused", ROOT, Int.MAX_VALUE - 1, Int.MAX_VALUE - 1)
    }
    fun snapshot():List<Entry> = entrySnapshot ?: java.util.Collections.unmodifiableList(entries.values.toList()).also{entrySnapshot=it}
    fun get(id: String) = entries[id]
    fun children(parent: String, o: Orientation, visibleOnly: Boolean = true): List<Entry> {
        val key=ChildKey(parent,o,visibleOnly)
        childCache[key]?.let{return it}
        val result=java.util.Collections.unmodifiableList(groupedEntries()[parent].orEmpty().filter {
            !visibleOnly || (visible(it)&&(parent != ROOT || (it.id != ARCHIVE && (it.id != NEW || showNew))))
        }.sortedBy{it.slot(o)})
        childCache[key]=result
        if(childCache.size>64)childCache.remove(childCache.keys.first())
        return result
    }
    /** Cache immutable flattened layouts, bounded by both key count and total rows. */
    fun folderRows(id:String,o:Orientation,columns:Int):List<FolderRow>{
        require(columns>0)
        val key=RowsKey(id,o,columns)
        rowsCache[key]?.let{return it}
        val rows=FolderRows.build(this,id,o,columns)
        if(rows.size>4096)return rows
        while(rowsCache.isNotEmpty()&&(rowsCache.size>=8||cachedRowCount+rows.size>4096)){
            cachedRowCount-=requireNotNull(rowsCache.remove(rowsCache.keys.first())).size
        }
        rowsCache[key]=rows;cachedRowCount+=rows.size
        return rows
    }
    fun isArchived(id: String): Boolean {
        var p = entries[id]?.parent ?: return false
        val seen = hashSetOf<String>()
        while (p != ROOT && seen.add(p)) {
            if (p == ARCHIVE) return true
            p = entries[p]?.parent ?: return false
        }
        return false
    }
    fun restore(data: List<Entry>, ready: Boolean): Boolean {
        val next = LinkedHashMap(data.associateBy { it.id })
        next[ARCHIVE]?.let { next[ARCHIVE] = it.copy(portrait=Int.MAX_VALUE-1,landscape=Int.MAX_VALUE-1) }
        if (next.size != data.size || !valid(next)) return false
        entries = next; initialized = ready; invalidateEntries(); return true
    }
    private fun valid(map: Map<String, Entry>): Boolean {
        if (map[NEW]?.let { it.kind == Kind.FOLDER && it.parent == ROOT } != true ||
            map[ARCHIVE]?.let { it.kind == Kind.FOLDER && it.parent == ROOT } != true || ROOT in map) return false
        val pslots = hashSetOf<Pair<String, Int>>(); val lslots = hashSetOf<Pair<String, Int>>()
        for (e in map.values) {
            if(e.folderModes!=null&&(e.kind!=Kind.FOLDER||e.folderModes !in 0..7))return false
            if(e.folderSymbol!=null&&(e.kind!=Kind.FOLDER||!FolderSymbols.valid(e.folderSymbol)))return false
            if(listOfNotNull(e.portraitPanel,e.landscapePanel).any{e.kind!=Kind.FOLDER||e.id==ARCHIVE||!it.valid()})return false
            if ((e.kind==Kind.WEB && (e.payload==null||WebLink.normalize(e.payload)!=e.payload||WebLink.id(e.payload)!=e.id)) ||
                (e.kind==Kind.PINNED && (e.payload.isNullOrBlank()||e.publisher.isNullOrBlank()||WebLink.pinnedId(e.publisher,e.payload)!=e.id))) return false
            if ((e.id!=ARCHIVE&&(e.portrait>MAX_SLOT||e.landscape>MAX_SLOT)) || e.portrait < 0 || e.landscape < 0 || !pslots.add(e.parent to e.portrait) ||
                !lslots.add(e.parent to e.landscape)) return false
            if (e.parent != ROOT && map[e.parent]?.kind != Kind.FOLDER) return false
            var p = e.parent; val seen = hashSetOf(e.id)
            while (p != ROOT) {
                if (!seen.add(p)||seen.size>MAX_DEPTH) return false
                p = map[p]?.parent ?: return false
            }
        }
        return true
    }
    private fun transaction(block: (LinkedHashMap<String, Entry>) -> Boolean): Boolean {
        val next = LinkedHashMap(entries)
        if (!block(next) || !valid(next)) return false
        entries = next; invalidateEntries(); return true
    }
    private fun firstFree(map: Map<String, Entry>, parent: String, o: Orientation): Int {
        val used = map.values.filter { it.parent == parent }.mapTo(hashSetOf()) { it.slot(o) }
        var n = 0; while (n in used) n++; return n
    }
    private fun tail(map: Map<String, Entry>, parent: String, o: Orientation): Int =
        (map.values.filter { it.parent == parent && it.id != ARCHIVE }.maxOfOrNull { it.slot(o) } ?: -1) + 1
    private fun add(map: LinkedHashMap<String, Entry>, id: String, kind: Kind, label: String, parent: String) {
        map[id] = Entry(id, kind, label, parent, firstFree(map,parent,Orientation.PORTRAIT), firstFree(map,parent,Orientation.LANDSCAPE))
    }
    // A snapshot must be authoritative for the scanned profile. No automatic reordering.
    fun reconcile(catalog: List<CatalogItem>, authoritative: Boolean = true, rootCapacity: Int = Int.MAX_VALUE, orientation: Orientation = Orientation.PORTRAIT, authoritativeScopes:Set<String>?=null, preserveIds:Set<String> = emptySet(), rootReserved:Map<Orientation,Set<Int>> = emptyMap(), autoCategories:Boolean = true): Boolean {
        if (!authoritative) return false
        val ids = catalog.mapTo(hashSetOf()) { it.id }
        if(ids.size!=catalog.size)return false
        fun shouldRemove(e:Entry)=e.kind==Kind.APP&&e.id !in ids&&e.id !in preserveIds&&
            (authoritativeScopes==null||ProfileIdentity.removable(e.id,authoritativeScopes,preserveIds))
        // Repeated HOME resumes usually report the same installed applications.
        // Entries are already validated; a no-op scan need not copy, sort, allocate
        // slots, validate the entire hierarchy or invalidate the prepared search.
        // Initial reconciliation and changes in authoritative scope still follow
        // the transaction path whenever an entry actually needs to change.
        if(initialized&&catalog.all{app->entries[app.id]?.let{it.kind==Kind.APP&&it.label==app.label}==true}&&
            entries.values.none(::shouldRemove))return true
        val first = !initialized
        // Only new entries require sorted slot allocation. Updating existing labels
        // does not change order or geometry; preserve the first-install path.
        val additions=if(first)catalog else catalog.filter{it.id !in entries}
        val sortedAdditions=additions.map{it to it.label.lowercase(java.util.Locale.ROOT)}
            .sortedWith(compareBy({it.second},{it.first.id})).map{it.first}
        val remembered=LinkedHashMap(removed)
        val ok = transaction { map ->
            val iterator=map.entries.iterator()
            while(iterator.hasNext()){
                val e=iterator.next().value
                if(shouldRemove(e)){remembered[e.id]=e;iterator.remove()}
            }
            if(!first){
                for(app in catalog){
                    val old=map[app.id] ?: continue
                    if(old.kind!=Kind.APP)return@transaction false
                    if(old.label!=app.label)map[app.id]=old.copy(label=app.label)
                }
                // Removal/rename-only scans need no occupied-slot index.
                if(sortedAdditions.isEmpty())return@transaction true
            }
            // Allocate slots from per-parent sets; avoid rescanning the entire catalog for each app.
            val occupied=mutableMapOf<Pair<String,Orientation>,MutableSet<Int>>()
            val cursors=mutableMapOf<Pair<String,Orientation>,Int>()
            fun used(parent:String,o:Orientation)=occupied.getOrPut(parent to o){hashSetOf()}
            fun reserve(e:Entry){
                used(e.parent,Orientation.PORTRAIT).add(e.portrait)
                used(e.parent,Orientation.LANDSCAPE).add(e.landscape)
            }
            map.values.forEach(::reserve)
            for((ori,slots) in rootReserved)used(ROOT,ori).addAll(slots)
            fun next(parent:String,o:Orientation):Int{
                val key=parent to o
                var n=cursors[key] ?: 0
                val slots=used(parent,o)
                while(n in slots)n++
                cursors[key]=n
                return n
            }
            fun insert(id:String,kind:Kind,label:String,parent:String){
                val e=Entry(id,kind,label,parent,next(parent,Orientation.PORTRAIT),next(parent,Orientation.LANDSCAPE))
                map[id]=e;reserve(e)
            }
            for (app in sortedAdditions) {
                val old = map[app.id]
                if (old != null) { if (old.kind != Kind.APP) return@transaction false; if(old.label!=app.label)map[app.id] = old.copy(label=app.label); continue }
                val prior=remembered.remove(app.id)
                if(restoreReinstalled && prior!=null && (prior.parent==ROOT||map[prior.parent]?.kind==Kind.FOLDER) &&
                    (prior.parent!=ROOT||prior.slot(orientation)<rootCapacity) &&
                    prior.portrait in 0..MAX_SLOT&&prior.landscape in 0..MAX_SLOT&&
                    prior.portrait !in used(prior.parent,Orientation.PORTRAIT)&&prior.landscape !in used(prior.parent,Orientation.LANDSCAPE)){
                    val restored=prior.copy(label=app.label,unopened=true);map[app.id]=restored;reserve(restored);continue
                }
                val category = app.category
                val dest = if (autoCategories && (first || app.categoryKey != null) && !category.isNullOrBlank()) {
                    val target = categoryTarget(map,app)
                    if (target !in map && next(ROOT,orientation)<rootCapacity && next(ROOT,Orientation.PORTRAIT)<=MAX_SLOT && next(ROOT,Orientation.LANDSCAPE)<=MAX_SLOT && !locked) insert(target,Kind.FOLDER,category,ROOT)
                    if(map[target]?.kind==Kind.FOLDER)target else NEW
                } else NEW
                insert(app.id,Kind.APP,app.label,dest)
                if(!first)map[app.id]=map.getValue(app.id).copy(unopened=true)
            }; true
        }
        if (ok) {
            initialized = true
            if(remembered!=removed){
                // Keep insertion order and the latest 4000 records without copying
                // the unchanged removal history on a label-only refresh.
                val excess=(remembered.size-4000).coerceAtLeast(0)
                val iterator=remembered.entries.iterator()
                repeat(excess){iterator.next();iterator.remove()}
                removed=remembered;deletedSnapshot=null
            }
        }
        return ok
    }
    fun createWeb(name:String,input:String,parent:String=NEW,orientation:Orientation=Orientation.PORTRAIT,capacity:Int=Int.MAX_VALUE):Boolean{
        val url=WebLink.normalize(input) ?: return false
        val id=WebLink.id(url)
        if(locked||id in entries||freeSlot(parent,orientation)>=capacity)return false
        return transaction{map->add(map,id,Kind.WEB,name.trim().ifEmpty{url},parent);map[id]=map.getValue(id).copy(payload=url);true}
    }
    fun addPinned(publisher:String,shortcut:String,name:String):Boolean{
        if(locked||publisher.isBlank()||shortcut.isBlank())return false
        val id=WebLink.pinnedId(publisher,shortcut)
        if(id in entries)return true
        return transaction{map->add(map,id,Kind.PINNED,name.ifBlank{publisher},NEW);map[id]=map.getValue(id).copy(payload=shortcut,publisher=publisher);true}
    }
    fun deleteShortcut(id:String):Boolean{
        if(locked)return false
        return transaction{map->
            if(map[id]?.kind !in listOf(Kind.WEB,Kind.PINNED))return@transaction false
            map.remove(id);true
        }
    }
    fun createFolder(id: String, name: String, parent: String, orientation: Orientation = Orientation.PORTRAIT, capacity: Int = Int.MAX_VALUE): Boolean {
        if (locked || id in entries || name.isBlank() || freeSlot(parent,orientation)>=capacity) return false
        return transaction { add(it,id,Kind.FOLDER,name.trim(),parent); true }
    }
    fun rename(id: String, name: String): Boolean {
        if (locked || id == NEW || id == ARCHIVE || name.isBlank()) return false
        return transaction { map -> val e=map[id] ?: return@transaction false
            if (e.kind != Kind.FOLDER) return@transaction false
            map[id]=e.copy(label=name.trim()); true }
    }
    fun setFolderModes(id:String,mask:Int?):Boolean{
        if(locked||(mask!=null&&mask !in 0..7))return false
        return transaction{map->
            val entry=map[id] ?: return@transaction false
            if(entry.kind!=Kind.FOLDER)return@transaction false
            map[id]=entry.copy(folderModes=mask);true
        }
    }
    fun setFolderSymbol(id:String,key:String?):Boolean{
        if(locked||(key!=null&&!FolderSymbols.valid(key)))return false
        return transaction{map->
            val e=map[id] ?: return@transaction false
            if(e.kind!=Kind.FOLDER)return@transaction false
            map[id]=e.copy(folderSymbol=key,folderIcon=null);true
        }
    }
    fun styleFolder(id: String, color: Int, iconId: String?): Boolean {
        if(locked) return false
        return transaction { map ->
            val e=map[id] ?: return@transaction false
            if(e.kind!=Kind.FOLDER || (iconId!=null && folderApps(id,Orientation.PORTRAIT,true).none{it.id==iconId})) return@transaction false
            map[id]=e.copy(folderColor=color,folderIcon=iconId,folderSymbol=if(iconId!=null)null else e.folderSymbol);true
        }
    }
    private fun alphabetical(apps:List<Entry>,locale:java.util.Locale):List<Entry>{
        val collator=java.text.Collator.getInstance(locale).apply{
            strength=java.text.Collator.PRIMARY
            decomposition=java.text.Collator.CANONICAL_DECOMPOSITION
        }
        return apps.sortedWith{a,b->
            val cmp=collator.compare(a.label,b.label)
            if(cmp!=0)cmp else a.id.compareTo(b.id)
        }
    }
    // Linear allocation, with all non-moving slots reserved, including invisible profiles.
    private fun allocateRootSlots(map:Map<String,Entry>,moving:Set<String>,o:Orientation,count:Int,capacity:Int):List<Int>?{
        val limit=capacity.coerceIn(0,MAX_SLOT+1)
        val used=map.values.filter{it.parent==ROOT&&it.id !in moving}.mapTo(hashSetOf()){it.slot(o)}
        val slots=ArrayList<Int>(count)
        for(i in 0 until limit){
            if(slots.size==count)break
            if(i !in used)slots.add(i)
        }
        return slots.takeIf{it.size==count}
    }
    /** Recursively extract visible apps only; preserve all folders and shortcuts. */
    fun extractableApps(folder:String):List<Entry>{
        if(get(folder)?.kind!=Kind.FOLDER||folder==ARCHIVE||isArchived(folder))return emptyList()
        return folderApps(folder,Orientation.PORTRAIT,true).filter{it.kind==Kind.APP}
    }
    fun extractAppsToDesktop(folder:String,o:Orientation,capacity:Int=Int.MAX_VALUE,locale:java.util.Locale=java.util.Locale.getDefault()):Boolean{
        if(locked)return false
        val apps=alphabetical(extractableApps(folder),locale)
        if(apps.isEmpty())return false
        return transaction{map->
            val portrait=allocateRootSlots(map,emptySet(),Orientation.PORTRAIT,apps.size,if(o==Orientation.PORTRAIT)capacity else Int.MAX_VALUE) ?: return@transaction false
            val landscape=allocateRootSlots(map,emptySet(),Orientation.LANDSCAPE,apps.size,if(o==Orientation.LANDSCAPE)capacity else Int.MAX_VALUE) ?: return@transaction false
            val moved=apps.mapTo(hashSetOf()){it.id}
            for((index,app) in apps.withIndex())map[app.id]=app.copy(parent=ROOT,portrait=portrait[index],landscape=landscape[index])
            // Folder artwork referencing an extracted descendant must not become stale.
            map.values.filter{it.kind==Kind.FOLDER&&it.folderIcon in moved}.forEach{map[it.id]=it.copy(folderIcon=null)}
            true
        }
    }
    private fun categoryTarget(map:Map<String,Entry>,app:CatalogItem):String{
        val id="category:"+(app.categoryKey ?: app.category.orEmpty())
        if(map[id]?.kind==Kind.FOLDER)return id
        val legacy=when(app.categoryKey){
            "games"->listOf("Games","Игры")
            "media"->listOf("Media","Медиа")
            "social"->listOf("Communication","Общение")
            "productivity"->listOf("Productivity","Продуктивность")
            "maps"->listOf("Maps","Карты")
            "news"->listOf("News","Новости")
            else->emptyList()
        }.plus(app.category.orEmpty())
        return legacy.map{"category:"+it}.firstOrNull{map[it]?.kind==Kind.FOLDER} ?: id
    }
    /** Explicit regrouping of visible apps from root, New and generated folders.
     * User folders, shortcuts, archive and existing folder identities are preserved.
     * Widget slots are reserved before allocating any new root folders.
     */
    fun sortByCategories(catalog:List<CatalogItem>,o:Orientation,capacity:Int,
                         reserved:Map<Orientation,Set<Int>> = emptyMap(),
                         locale:java.util.Locale=java.util.Locale.getDefault()):Boolean{
        if(locked)return false
        val classified=catalog.filter{!it.categoryKey.isNullOrBlank()&&!it.category.isNullOrBlank()}.associateBy{it.id}
        val candidates=alphabetical(entries.values.filter{e->
            e.kind==Kind.APP&&visible(e)&&e.id in classified&&!isArchived(e.id)&&
                (e.parent==ROOT||e.parent==NEW||e.parent.startsWith("category:")&&entries[e.parent]?.parent==ROOT)
        },locale)
        if(candidates.isEmpty())return false
        return transaction{map->
            val occupied=mutableMapOf<Pair<String,Orientation>,MutableSet<Int>>()
            val cursor=mutableMapOf<Pair<String,Orientation>,Int>()
            fun used(parent:String,ori:Orientation)=occupied.getOrPut(parent to ori){hashSetOf()}
            for(e in map.values){
                used(e.parent,Orientation.PORTRAIT).add(e.portrait)
                used(e.parent,Orientation.LANDSCAPE).add(e.landscape)
            }
            for((ori,slots) in reserved)used(ROOT,ori).addAll(slots)
            fun slot(parent:String,ori:Orientation):Int{
                val key=parent to ori
                var n=cursor[key]?:0
                while(n in used(parent,ori))n++
                cursor[key]=n
                return n
            }
            fun put(e:Entry){
                map[e.id]=e
                used(e.parent,Orientation.PORTRAIT).add(e.portrait)
                used(e.parent,Orientation.LANDSCAPE).add(e.landscape)
            }
            val moved=hashSetOf<String>()
            for(e in candidates){
                val app=classified.getValue(e.id)
                val target=categoryTarget(map,app)
                if(e.parent==target)continue
                if(target !in map){
                    // A desktop app may itself occupy the only available slot.
                    // Do not relocate it unless a destination can be allocated.
                    val p=slot(ROOT,Orientation.PORTRAIT)
                    val l=slot(ROOT,Orientation.LANDSCAPE)
                    if(p>MAX_SLOT||l>MAX_SLOT||(if(o==Orientation.PORTRAIT)p else l)>=capacity)continue
                    put(Entry(target,Kind.FOLDER,app.category.orEmpty(),ROOT,p,l))
                }
                if(map[target]?.kind!=Kind.FOLDER)continue
                val p=slot(target,Orientation.PORTRAIT)
                val l=slot(target,Orientation.LANDSCAPE)
                if(p>MAX_SLOT||l>MAX_SLOT)continue
                used(e.parent,Orientation.PORTRAIT).remove(e.portrait)
                used(e.parent,Orientation.LANDSCAPE).remove(e.landscape)
                cursor.remove(e.parent to Orientation.PORTRAIT)
                cursor.remove(e.parent to Orientation.LANDSCAPE)
                put(e.copy(parent=target,portrait=p,landscape=l))
                moved.add(e.id)
            }
            map.values.filter{it.kind==Kind.FOLDER&&it.folderIcon in moved}.forEach{
                map[it.id]=it.copy(folderIcon=null)
            }
            moved.isNotEmpty()
        }
    }
    /** Compact visible desktop apps in alphabetical order, leaving all other slots reserved. */
    fun sortDesktopApps(o:Orientation,capacity:Int=Int.MAX_VALUE,locale:java.util.Locale=java.util.Locale.getDefault()):Boolean{
        if(locked)return false
        val apps=alphabetical(children(ROOT,o).filter{it.kind==Kind.APP},locale)
        if(apps.isEmpty())return false
        return transaction{map->
            val ids=apps.mapTo(hashSetOf()){it.id}
            val slots=allocateRootSlots(map,ids,o,apps.size,capacity) ?: return@transaction false
            for((index,app) in apps.withIndex())map[app.id]=app.at(o,slots[index])
            true
        }
    }
    /** Edit a root folder atomically. No duplicated entries and no displaced apps.
     * An explicit resize may not collapse any other currently expanded panel.
     */
    fun setFolderPanel(id:String,o:Orientation,rect:GridRectangle,metrics:GridMetrics,widgetSlots:Set<Int> = emptySet()):Boolean{
        if(locked||id==ARCHIVE||!rect.fits(metrics))return false
        val current=entries[id] ?: return false
        if(current.kind!=Kind.FOLDER||current.parent!=ROOT||rect.anchor in widgetSlots)return false
        if(entries.values.any{it.id!=id&&it.parent==ROOT&&it.slot(o)==rect.anchor})return false
        val oldPlan=FolderPanelGeometry.plan(snapshot(),o,metrics,widgetSlots)
        val old=current.panel(o)
        val desired=if(rect.columns==1&&rect.rows==1)null
            else (old ?: FolderPanel(rect.columns,rect.rows)).copy(columns=rect.columns,rows=rect.rows)
        if(desired!=null&&!desired.valid())return false
        return transaction{map->
            map[id]=current.at(o,rect.anchor).withPanel(o,desired)
            val plan=FolderPanelGeometry.plan(map.values.toList(),o,metrics,widgetSlots)
            val otherOld=oldPlan.expanded.filter{it.id!=id}
            if(!plan.expanded.containsAll(otherOld))return@transaction false
            if(desired!=null&&plan.expanded.none{it.id==id&&it.rectangle==rect})return@transaction false
            true
        }
    }
    /** Scroll is presentation state, not a layout mutation; allowed when layout is locked. */
    fun rememberFolderScroll(id:String,o:Orientation,firstId:String?,index:Int,offsetDp:Int):Boolean{
        val e=entries[id] ?: return false
        val panel=e.panel(o) ?: return false
        val next=panel.copy(firstId=firstId,firstIndex=index,offsetDp=offsetDp)
        if(!next.valid())return false
        if(firstId!=null&&entries[firstId]?.parent!=id)return false
        if(next==panel)return false
        return transaction{it[id]=e.withPanel(o,next);true}
    }
    fun fitsRoot(o: Orientation, capacity: Int): Boolean =
        capacity>0 && children(ROOT,o).all { it.slot(o)<capacity }
    fun freeSlot(parent: String,o: Orientation): Int = firstFree(entries,parent,o)
    fun setNewVisible(visible: Boolean): Boolean {
        if (locked) return false
        showNew=visible; return true
    }
    fun deleteFolder(id: String): Boolean {
        if (locked || id == ARCHIVE) return false
        if (id == NEW) return setNewVisible(false)
        return transaction { map ->
            if (map[id]?.kind != Kind.FOLDER) return@transaction false
            val kids=map.values.filter { it.parent==id }.sortedBy { it.portrait }
            map.remove(id)
            // All children move to NEW; reserve existing slots in both orientations,
            // then fill holes in the same portrait order as the former firstFree loop.
            val occupied=map.values.filter{it.parent==NEW}
            val portrait=occupied.mapTo(hashSetOf()){it.portrait}
            val landscape=occupied.mapTo(hashSetOf()){it.landscape}
            var p=0;var l=0
            for(e in kids){
                while(p in portrait)p++
                while(l in landscape)l++
                map.remove(e.id)
                map[e.id]=e.copy(parent=NEW,portrait=p,landscape=l)
                portrait.add(p++);landscape.add(l++)
            }
            true
        }
    }
    fun moveInto(id: String, parent: String, orientation: Orientation = Orientation.PORTRAIT, capacity: Int = Int.MAX_VALUE): Boolean {
        if (!canMoveInto(id,parent) || (get(id)?.parent!=parent && freeSlot(parent,orientation)>=capacity)) return false
        return transaction { map ->
            val e=map.remove(id) ?: return@transaction false
            map[id]=e.copy(parent=parent, portrait=firstFree(map,parent,Orientation.PORTRAIT),
                landscape=firstFree(map,parent,Orientation.LANDSCAPE)); true
        }
    }
    fun mergeApps(source: String, target: String, folderId: String, name: String): Boolean {
        if (locked || source==target || folderId in entries || name.isBlank()) return false
        return transaction { map ->
            val a=map[source] ?: return@transaction false; val b=map[target] ?: return@transaction false
            if (a.kind==Kind.FOLDER || b.kind==Kind.FOLDER) return@transaction false
            map.remove(source); map.remove(target)
            map[folderId]=Entry(folderId,Kind.FOLDER,name,b.parent,b.portrait,b.landscape)
            map[target]=b.copy(parent=folderId,portrait=0,landscape=0)
            map[source]=a.copy(parent=folderId,portrait=1,landscape=1); true
        }
    }
    fun place(id: String, parent: String, slot: Int, o: Orientation, capacity: Int = Int.MAX_VALUE): Boolean {
        if (locked || slot !in 0 until capacity || id==ARCHIVE || (id==NEW && parent!=ROOT)) return false
        val other=if(o==Orientation.PORTRAIT) Orientation.LANDSCAPE else Orientation.PORTRAIT
        return transaction { map ->
            val source=map[id] ?: return@transaction false
            if (source.parent==parent && source.slot(o)==slot) return@transaction true
            val occupied=map.values.firstOrNull { it.parent==parent && it.slot(o)==slot }
            if (occupied?.let{!visible(it)}==true || occupied?.id==ARCHIVE || (occupied?.id==NEW && source.parent!=ROOT)) return@transaction false
            map.remove(id)
            val moving=if(source.parent==parent) source.at(o,slot) else source.copy(parent=parent)
                .at(o,slot).at(other,firstFree(map,parent,other))
            if (occupied!=null) when(collision) {
                Collision.SWAP -> {
                    map.remove(occupied.id)
                    val displaced=if(source.parent==parent) occupied.at(o,source.slot(o)) else
                        occupied.copy(parent=source.parent).at(o,source.slot(o)).at(other,firstFree(map,source.parent,other))
                    map[occupied.id]=displaced
                }
                Collision.APPEND_DISPLACED -> {
                    val n=tail(map,parent,o)
                    if(n>=capacity) return@transaction false
                    map[occupied.id]=occupied.at(o,n)
                }
                Collision.SHIFT -> {
                    var n=slot
                    val bySlot=map.values.filter { it.parent==parent }.associateBy { it.slot(o) }
                    while(n in bySlot && n<capacity){if(bySlot[n]?.let{!visible(it)}==true)return@transaction false;n++}
                    if(n>=capacity) return@transaction false
                    for(k in n-1 downTo slot) { val e=bySlot.getValue(k); map[e.id]=e.at(o,k+1) }
                }
            }
            map[id]=moving; true
        }
    }
    fun folderTargets(o: Orientation): List<Pair<Entry, Int>> {
        val result=mutableListOf<Pair<Entry,Int>>()
        val grouped=entries.values.filter{it.kind==Kind.FOLDER}.groupBy{it.parent}
        fun visit(parent: String, depth: Int) {
            for(e in grouped[parent].orEmpty().sortedBy{it.slot(o)}) {
                result.add(e to depth)
                visit(e.id,depth+1)
            }
        }
        visit(ROOT,0)
        return result
    }
    fun folderApps(id: String, o: Orientation, descendants: Boolean): List<Entry> {
        val result=mutableListOf<Entry>()
        fun visit(folder: String) {
            for(e in children(folder,o)) {
                if(e.kind!=Kind.FOLDER) result.add(e) else if(descendants) visit(e.id)
            }
        }
        visit(id)
        return result
    }
    fun canMoveInto(id: String, dest: String): Boolean {
        if(locked || id==NEW || id==ARCHIVE || id==dest || (dest!=ROOT && get(dest)?.kind!=Kind.FOLDER)) return false
        if(get(id)==null || get(id)?.parent==dest) return false
        var p=dest
        while(p!=ROOT) { if(p==id) return false; p=get(p)?.parent ?: return false }
        return true
    }
    fun searchEntries(includeFolders:Boolean=false):List<Entry>{
        val all=searchWithFolders ?: run{
            val archived=hashSetOf<String>()
            if(!includeHidden){
                // Compute archived descendants once per committed catalog snapshot.
                val children=groupedEntries()
                val pending=ArrayDeque<String>()
                pending.add(ARCHIVE)
                while(pending.isNotEmpty()){
                    val parent=pending.removeFirst()
                    children[parent].orEmpty().forEach{if(archived.add(it.id)&&it.kind==Kind.FOLDER)pending.add(it.id)}
                }
            }
            java.util.Collections.unmodifiableList(entries.values.filter{
                visible(it)&&it.id!=NEW&&it.id!=ARCHIVE&&it.id !in archived
            }).also{searchWithFolders=it}
        }
        if(includeFolders)return all
        return searchWithoutFolders ?: java.util.Collections.unmodifiableList(
            all.filter{it.kind!=Kind.FOLDER}
        ).also{searchWithoutFolders=it}
    }
    fun search(query:String,aliases:Map<String,List<String>> = emptyMap(),extended:Boolean=true):List<Entry> =
        SearchMatcher.search(query,searchEntries(),aliases,extended)
}
