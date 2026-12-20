// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

enum class Orientation { PORTRAIT, LANDSCAPE }
enum class Collision { SWAP, APPEND_DISPLACED, SHIFT }
enum class Kind { APP, FOLDER, WEB, PINNED }
data class Entry(val id: String, val kind: Kind, val label: String, val parent: String,
                 val portrait: Int, val landscape: Int, val folderColor: Int = 0xff80cbc4.toInt(), val folderIcon: String? = null, val payload: String? = null, val publisher: String? = null, val folderModes:Int?=null, val unopened:Boolean=false, val folderSymbol:String?=null, val portraitPanel:FolderPanel?=null, val landscapePanel:FolderPanel?=null, val openStyle:FolderOpenStyle?=null) {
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
    internal var legacyFoldersMigrated=false
        private set
    private var legacyArchivedFolders=emptySet<String>()
    var restoreReinstalled = true
    // Workspace mutations are confined to the owning thread. Cached immutable
    // projections share Entry instances; invalidate only after a committed mutation
    // or a visibility change, not for each character typed in search.
    // Structural index is independent of visibility preferences.
    private var byParent:Map<String,List<Entry>>?=null
    private data class ChildKey(val parent:String,val orientation:Orientation,val visibleOnly:Boolean)
    private val childCache=ProjectionCache<ChildKey,List<Entry>>(64,4096){it.size}
    private data class RowsKey(val folder:String,val orientation:Orientation,val columns:Int)
    // Count row objects AND entry references; a wide row is not a cheap row.
    private val rowsCache=ProjectionCache<RowsKey,List<FolderRow>>(8,4096){rows->
        rows.size+rows.sumOf{row->when(row){is FolderRow.Header->1;is FolderRow.Icons->row.entries.size}}
    }
    private fun invalidateFolderProjections(){childCache.clear();rowsCache.clear()}
    /** Optional derived state only. The layout, visibility and removal history
     * remain authoritative and attached views may keep their immutable snapshots. */
    internal fun releaseProjections(){
        byParent=null;invalidateFolderProjections();entrySnapshot=null
        deletedSnapshot=null;newHighlights=null;invalidateSearch()
    }
    internal fun projectionWeights()=childCache.weight to rowsCache.weight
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
                if(e.parent!=ROOT)add(e.parent)
            }
        }.also{newHighlights=it}
        return id in highlights
    }
    fun markOpened(id:String):Boolean{
        val e=entries[id] ?: return false
        if(e.kind!=Kind.APP||!e.unopened)return false
        replacePresentationEntry(e.copy(unopened=false),affectsSearch=true)
        return true
    }
    /** Only callers that preserve id, parent and slots may use this path.
     * Their local field checks suffice: no graph, slot or geometry changes.
     * Never mutate already published lists or Entry instances. */
    private fun replacePresentationEntry(next:Entry,affectsSearch:Boolean){
        entries[next.id]=next
        entrySnapshot=null
        byParent=null
        childCache.removeWhere{it.parent==next.parent}
        rowsCache.removeWhere{it.folder==next.id||it.folder==next.parent}
        if(affectsSearch){newHighlights=null;invalidateSearch()}
    }
    private fun invalidateEntries(){
        newHighlights=null
        byParent=null
        invalidateFolderProjections()
        entrySnapshot=null
        invalidateSearch()
    }
    private var searchProjection:List<Entry>?=null
    private fun invalidateSearch(){searchProjection=null}
    var visibleProfileApps:Set<String> = emptySet()
        set(value){
            if(field==value)return
            field=java.util.Collections.unmodifiableSet(HashSet(value))
            newHighlights=null
            childCache.removeWhere{it.visibleOnly}
            rowsCache.clear()
            invalidateSearch()
        }
    fun visible(e:Entry)=e.kind!=Kind.APP||!ProfileIdentity.secondary(e.id)||e.id in visibleProfileApps
    fun removedSnapshot():List<Entry> = deletedSnapshot ?: java.util.Collections.unmodifiableList(removed.values.toList()).also{deletedSnapshot=it}
    fun restoreRemoved(data:List<Entry>){
        removed=LinkedHashMap(data.filter{it.kind==Kind.APP&&it.id !in entries&&it.portrait>=0&&it.landscape>=0}.takeLast(4000).map{
            if(it.parent in legacyArchivedFolders)it.copy(parent=ARCHIVE) else it
        }.associateBy{it.id})
        deletedSnapshot=null
    }
    var showNew = true
        set(value){if(field!=value){field=value;childCache.removeWhere{it.parent==ROOT&&it.visibleOnly}}}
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
        childCache.get(key)?.let{return it}
        val result=java.util.Collections.unmodifiableList(groupedEntries()[parent].orEmpty().filter {
            !visibleOnly || (visible(it)&&(parent != ROOT || (it.id != ARCHIVE && (it.id != NEW || showNew))))
        }.sortedBy{it.slot(o)})
        childCache.put(key,result)
        return result
    }
    /** Cache immutable compact layouts, bounded by keys, rows and entry references. */
    fun folderRows(id:String,o:Orientation,columns:Int):List<FolderRow>{
        require(columns>0)
        val key=RowsKey(id,o,columns)
        rowsCache.get(key)?.let{return it}
        val rows=FolderRows.build(this,id,o,columns)
        rowsCache.put(key,rows)
        return rows
    }
    fun isArchived(id: String): Boolean = entries[id]?.parent==ARCHIVE
    fun restore(data: List<Entry>, ready: Boolean): Boolean {
        val next = LinkedHashMap(data.associateBy { it.id })
        next[ARCHIVE]?.let { next[ARCHIVE] = it.copy(portrait=Int.MAX_VALUE-1,landscape=Int.MAX_VALUE-1) }
        if (next.size != data.size || !valid(next)) return false
        entries = next; initialized = ready; legacyArchivedFolders=emptySet(); legacyFoldersMigrated=false; invalidateEntries(); return true
    }
    /** Only persisted legacy data may contain nested folders. Validate the
     * original graph before flattening, then validate the new flat graph.
     * Live mutations and ordinary restore remain strict.
     */
    internal fun restoreLegacy(data:List<Entry>,ready:Boolean):Boolean{
        if(data.none{it.kind==Kind.FOLDER&&it.parent!=ROOT})return restore(data,ready)
        val old=LinkedHashMap(data.associateBy{it.id})
        old[ARCHIVE]?.let{old[ARCHIVE]=it.copy(portrait=Int.MAX_VALUE-1,landscape=Int.MAX_VALUE-1)}
        if(old.size!=data.size||!valid(old,legacy=true))return false
        val archived=old.values.filter{e->
            if(e.kind!=Kind.FOLDER||e.parent==ROOT)false else{
                var parent=e.parent
                while(parent!=ROOT&&parent!=ARCHIVE)parent=old.getValue(parent).parent
                parent==ARCHIVE
            }
        }.mapTo(hashSetOf()){it.id}
        val occupied=SlotOccupancy()
        for(e in old.values)if(!(e.kind==Kind.FOLDER&&e.parent!=ROOT)&&e.parent !in archived)occupied.reserve(e)
        val next=LinkedHashMap<String,Entry>()
        for(e in old.values){
            val dest=when{
                e.kind==Kind.FOLDER&&e.parent!=ROOT->ROOT
                e.parent in archived->ARCHIVE
                else->null
            }
            if(dest==null){next[e.id]=e;continue}
            val p=occupied.next(dest,Orientation.PORTRAIT)
            val l=occupied.next(dest,Orientation.LANDSCAPE)
            if(p>MAX_SLOT||l>MAX_SLOT)return false
            val moved=e.copy(parent=dest,portrait=p,landscape=l,
                portraitPanel=if(e.kind==Kind.FOLDER)null else e.portraitPanel,
                landscapePanel=if(e.kind==Kind.FOLDER)null else e.landscapePanel)
            next[e.id]=moved;occupied.reserve(moved)
        }
        // An icon or scroll anchor referring to a former descendant is stale.
        for(e in next.values.toList())if(e.kind==Kind.FOLDER){
            val icon=e.folderIcon?.takeIf{next[it]?.parent==e.id}
            fun clean(panel:FolderPanel?)=panel?.let{
                if(it.firstId!=null&&next[it.firstId]?.parent!=e.id)it.copy(firstId=null,firstIndex=0,offsetDp=0) else it
            }
            next[e.id]=e.copy(folderIcon=icon,portraitPanel=clean(e.portraitPanel),landscapePanel=clean(e.landscapePanel))
        }
        if(!valid(next))return false
        entries=next;initialized=ready;legacyArchivedFolders=archived;legacyFoldersMigrated=true;invalidateEntries()
        return true
    }
    private fun valid(map: Map<String, Entry>,legacy:Boolean=false): Boolean {
        if (map[NEW]?.let { it.kind == Kind.FOLDER && it.parent == ROOT } != true ||
            map[ARCHIVE]?.let { it.kind == Kind.FOLDER && it.parent == ROOT } != true || ROOT in map) return false
        // Resolve each distinct ancestor chain once per validation. Depth
        // includes the entry itself, matching the original MAX_DEPTH rule.
        val depths=HashMap<String,Int>()
        val path=ArrayList<String>(MAX_DEPTH)
        fun folderDepth(id:String):Int{
            if(id==ROOT)return 0
            depths[id]?.let{return it}
            path.clear()
            var current=id
            while(current!=ROOT&&current !in depths){
                val folder=map[current] ?: return -1
                if(folder.kind!=Kind.FOLDER||path.size>=MAX_DEPTH||current in path)return -1
                path.add(current)
                current=folder.parent
            }
            var depth=if(current==ROOT)0 else depths.getValue(current)
            for(i in path.indices.reversed()){
                depth++
                if(depth>MAX_DEPTH)return -1
                depths[path[i]]=depth
            }
            return depths.getValue(id)
        }
        val slots=SlotOccupancy()
        for (e in map.values) {
            if(e.openStyle!=null&&(e.kind!=Kind.FOLDER||!e.openStyle.valid()))return false
            if(e.folderModes!=null&&(e.kind!=Kind.FOLDER||e.folderModes !in 0..7))return false
            if(e.folderSymbol!=null&&(e.kind!=Kind.FOLDER||!FolderSymbols.valid(e.folderSymbol)))return false
            if(e.portraitPanel?.let{e.kind!=Kind.FOLDER||e.id==ARCHIVE||!it.valid()}==true||
                e.landscapePanel?.let{e.kind!=Kind.FOLDER||e.id==ARCHIVE||!it.valid()}==true)return false
            if ((e.kind==Kind.WEB && (e.payload==null||WebLink.normalize(e.payload)!=e.payload||WebLink.id(e.payload)!=e.id)) ||
                (e.kind==Kind.PINNED && (e.payload.isNullOrBlank()||e.publisher.isNullOrBlank()||WebLink.pinnedId(e.publisher,e.payload)!=e.id))) return false
            if ((e.id!=ARCHIVE&&(e.portrait>MAX_SLOT||e.landscape>MAX_SLOT)) || e.portrait < 0 || e.landscape < 0 ||
                !slots.reserve(e)) return false
            if(legacy){
                val parentDepth=folderDepth(e.parent)
                if(parentDepth<0||parentDepth>=MAX_DEPTH)return false
            }else{
                if(e.kind==Kind.FOLDER&&e.parent!=ROOT)return false
                if(e.parent!=ROOT&&map[e.parent]?.kind!=Kind.FOLDER)return false
            }
        }
        return true
    }
    /** Per-parent sparse slots; ARCHIVE's sentinel must not allocate a huge bitmap.
     * Both orientation cursors are local to the same parent and reset on release.
     */
    private class SlotOccupancy{
        private class ParentSlots{
            val portrait=HashSet<Int>()
            val landscape=HashSet<Int>()
            var p=0
            var l=0
        }
        private val parents=HashMap<String,ParentSlots>()
        private fun at(parent:String)=parents.getOrPut(parent){ParentSlots()}
        fun used(parent:String,o:Orientation):MutableSet<Int>{
            val s=at(parent)
            return if(o==Orientation.PORTRAIT)s.portrait else s.landscape
        }
        fun reserve(e:Entry):Boolean{
            val s=at(e.parent)
            val p=s.portrait.add(e.portrait)
            val l=s.landscape.add(e.landscape)
            return p&&l
        }
        fun next(parent:String,o:Orientation):Int{
            val s=at(parent)
            if(o==Orientation.PORTRAIT){
                while(s.p in s.portrait)s.p++
                return s.p
            }
            while(s.l in s.landscape)s.l++
            return s.l
        }
        fun release(e:Entry){
            val s=at(e.parent)
            s.portrait.remove(e.portrait)
            s.landscape.remove(e.landscape)
            s.p=0;s.l=0
        }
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
    fun reconcile(catalog: List<CatalogItem>, authoritative: Boolean = true, rootCapacity: Int = Int.MAX_VALUE, orientation: Orientation = Orientation.PORTRAIT, authoritativeScopes:Set<String>?=null, preserveIds:Set<String> = emptySet(), rootReserved:Map<Orientation,Set<Int>> = emptyMap(), autoCategories:Boolean = true,
                  rootReservationProvider:(()->Map<Orientation,Set<Int>>)?=null,rootCapacityProvider:(()->Int)?=null): Boolean {
        if (!authoritative) return false
        val ids=HashSet<String>()
        var labelsCurrent=initialized
        for(app in catalog){
            if(!ids.add(app.id))return false
            val current=entries[app.id]
            if(current!=null&&current.kind!=Kind.APP)return false
            if(labelsCurrent&&current?.label!=app.label)labelsCurrent=false
        }
        fun shouldRemove(e:Entry)=e.kind==Kind.APP&&e.id !in ids&&e.id !in preserveIds&&
            (authoritativeScopes==null||ProfileIdentity.removable(e.id,authoritativeScopes,preserveIds))
        // Repeated HOME resumes usually report the same installed applications.
        // Entries are already validated; a no-op scan need not copy, sort, allocate
        // slots, validate the entire hierarchy or invalidate the prepared search.
        // Initial reconciliation and changes in authoritative scope still follow
        // the transaction path whenever an entry actually needs to change.
        if(labelsCurrent&&entries.values.none(::shouldRemove))return true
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
            // A fixed-grid measurement may traverse widget and panel geometry.
            // Evaluate only when a new root placement actually needs the limit.
            val capacity by lazy(LazyThreadSafetyMode.NONE){rootCapacityProvider?.invoke() ?: rootCapacity}
            // Allocate slots from per-parent sets; avoid rescanning the entire catalog for each app.
            val occupied=SlotOccupancy()
            fun used(parent:String,o:Orientation)=occupied.used(parent,o)
            fun reserve(e:Entry){occupied.reserve(e)}
            fun next(parent:String,o:Orientation)=occupied.next(parent,o)
            map.values.forEach(::reserve)
            for((ori,slots) in rootReserved)used(ROOT,ori).addAll(slots)
            // Widget/panel geometry is only needed on the insertion path.
            for((ori,slots) in rootReservationProvider?.invoke().orEmpty())used(ROOT,ori).addAll(slots)
            fun insert(id:String,kind:Kind,label:String,parent:String){
                val e=Entry(id,kind,label,parent,next(parent,Orientation.PORTRAIT),next(parent,Orientation.LANDSCAPE))
                map[id]=e;reserve(e)
            }
            for (app in sortedAdditions) {
                val old = map[app.id]
                if (old != null) { if (old.kind != Kind.APP) return@transaction false; if(old.label!=app.label)map[app.id] = old.copy(label=app.label); continue }
                val prior=remembered.remove(app.id)
                // An archived app must not become visible merely because a
                // migration or another archived item occupied its remembered slot.
                if(restoreReinstalled&&prior?.parent==ARCHIVE){
                    val p=prior.portrait.takeIf{it in 0..MAX_SLOT&&it !in used(ARCHIVE,Orientation.PORTRAIT)}
                        ?: next(ARCHIVE,Orientation.PORTRAIT)
                    val l=prior.landscape.takeIf{it in 0..MAX_SLOT&&it !in used(ARCHIVE,Orientation.LANDSCAPE)}
                        ?: next(ARCHIVE,Orientation.LANDSCAPE)
                    if(p>MAX_SLOT||l>MAX_SLOT)return@transaction false
                    val restored=prior.copy(label=app.label,portrait=p,landscape=l,unopened=true)
                    map[app.id]=restored;reserve(restored);continue
                }
                if(restoreReinstalled && prior!=null && (prior.parent==ROOT||map[prior.parent]?.kind==Kind.FOLDER) &&
                    (prior.parent!=ROOT||prior.slot(orientation)<capacity) &&
                    prior.portrait in 0..MAX_SLOT&&prior.landscape in 0..MAX_SLOT&&
                    prior.portrait !in used(prior.parent,Orientation.PORTRAIT)&&prior.landscape !in used(prior.parent,Orientation.LANDSCAPE)){
                    val restored=prior.copy(label=app.label,unopened=true);map[app.id]=restored;reserve(restored);continue
                }
                val category = app.category
                val dest = if (autoCategories && (first || app.categoryKey != null) && !category.isNullOrBlank()) {
                    val target = categoryTarget(map,app)
                    if (target !in map && !locked && next(ROOT,Orientation.PORTRAIT)<=MAX_SLOT && next(ROOT,Orientation.LANDSCAPE)<=MAX_SLOT && next(ROOT,orientation)<capacity) insert(target,Kind.FOLDER,category,ROOT)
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
        if (locked || parent!=ROOT || id in entries || name.isBlank() || freeSlot(parent,orientation)>=capacity) return false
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
    fun setFolderOpenStyle(id:String,style:FolderOpenStyle?):Boolean{
        if(locked||style?.valid()==false)return false
        return transaction{map->
            val entry=map[id] ?: return@transaction false
            if(entry.kind!=Kind.FOLDER)return@transaction false
            map[id]=entry.copy(openStyle=style?.takeUnless{it==FolderOpenStyle.DEFAULT});true
        }
    }
    /** Pack visible children in the active layout, in existing slot order.
     * Reserve unavailable profile slots; never change other folders or orientation. */
    fun compactFolder(id:String,o:Orientation):Boolean{
        if(locked||entries[id]?.kind!=Kind.FOLDER)return false
        val children=children(id,o,false)
        val reserved=children.filterNot(::visible).mapTo(hashSetOf()){it.slot(o)}
        var next=0
        val changes=ArrayList<Entry>()
        for(entry in children){
            if(!visible(entry))continue
            while(next in reserved)next++
            if(next>MAX_SLOT)return false
            if(entry.slot(o)!=next)changes.add(entry.at(o,next))
            next++
        }
        if(changes.isEmpty())return true
        return transaction{map->changes.forEach{map[it.id]=it};true}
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
            val occupied=SlotOccupancy()
            for(e in map.values)occupied.reserve(e)
            for((ori,slots) in reserved)occupied.used(ROOT,ori).addAll(slots)
            fun slot(parent:String,ori:Orientation)=occupied.next(parent,ori)
            fun put(e:Entry){map[e.id]=e;occupied.reserve(e)}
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
                occupied.release(e)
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
        if(locked)return false
        val next=FolderPanelGeometry.proposed(snapshot(),id,o,rect,metrics,widgetSlots) ?: return false
        return transaction{it[id]=next;true}
    }
    /** Scroll is presentation state, not a layout mutation; allowed when layout is locked. */
    fun rememberFolderScroll(id:String,o:Orientation,firstId:String?,index:Int,offsetDp:Int):Boolean{
        val e=entries[id] ?: return false
        val panel=e.panel(o) ?: return false
        val next=panel.copy(firstId=firstId,firstIndex=index,offsetDp=offsetDp)
        if(!next.valid())return false
        if(firstId!=null&&entries[firstId]?.parent!=id)return false
        if(next==panel)return false
        replacePresentationEntry(e.withPanel(o,next),affectsSearch=false)
        return true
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
    /** Archive a confirmed selection with one validation and one slot index.
     * Never publish a partial selection, including if either orientation is full. */
    fun archiveRecommended(ids:List<String>):Boolean{
        if(locked||ids.isEmpty()||ids.distinct().size!=ids.size)return false
        if(ids.any{id->get(id)?.let{it.kind==Kind.APP&&visible(it)&&it.parent!=ARCHIVE}!=true})return false
        return transaction{map->
            val occupied=SlotOccupancy()
            for(e in map.values)if(e.parent==ARCHIVE)occupied.reserve(e)
            for(id in ids){
                val e=map.remove(id) ?: return@transaction false
                val p=occupied.next(ARCHIVE,Orientation.PORTRAIT)
                val l=occupied.next(ARCHIVE,Orientation.LANDSCAPE)
                if(p>MAX_SLOT||l>MAX_SLOT)return@transaction false
                val archived=e.copy(parent=ARCHIVE,portrait=p,landscape=l)
                map[id]=archived
                if(!occupied.reserve(archived))return@transaction false
            }
            true
        }
    }
    fun mergeApps(source: String, target: String, folderId: String, name: String): Boolean {
        if (locked || source==target || folderId in entries || name.isBlank()) return false
        return transaction { map ->
            val a=map[source] ?: return@transaction false; val b=map[target] ?: return@transaction false
            if (a.kind==Kind.FOLDER || b.kind==Kind.FOLDER || b.parent!=ROOT) return@transaction false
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
            if(source.kind==Kind.FOLDER&&parent!=ROOT)return@transaction false
            if (source.parent==parent && source.slot(o)==slot) return@transaction true
            val occupied=map.values.firstOrNull { it.parent==parent && it.slot(o)==slot }
            if (occupied?.let{!visible(it)}==true || occupied?.id==ARCHIVE || (occupied?.id==NEW && source.parent!=ROOT)) return@transaction false
            map.remove(id)
            val moving=if(source.parent==parent) source.at(o,slot) else source.copy(parent=parent)
                .at(o,slot).at(other,firstFree(map,parent,other))
            if (occupied!=null) when(collision) {
                Collision.SWAP -> {
                    if(occupied.kind==Kind.FOLDER&&source.parent!=ROOT)return@transaction false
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
    fun folderTargets(o:Orientation):List<Pair<Entry,Int>> =
        children(ROOT,o,false).filter{it.kind==Kind.FOLDER}.map{it to 0}
    @Suppress("UNUSED_PARAMETER") // compatibility for existing callers; no descendant traversal
    fun folderApps(id:String,o:Orientation,descendants:Boolean=false):List<Entry> =
        children(id,o).filter{it.kind!=Kind.FOLDER}
    fun canMoveInto(id: String, dest: String): Boolean {
        if(locked || id==NEW || id==ARCHIVE || id==dest || (dest!=ROOT && get(dest)?.kind!=Kind.FOLDER)) return false
        val source=get(id) ?: return false
        if(source.parent==dest||source.kind==Kind.FOLDER&&dest!=ROOT)return false
        return true
    }
    fun searchEntries():List<Entry>{
        return searchProjection ?: run{
            java.util.Collections.unmodifiableList(entries.values.filter{
                it.kind!=Kind.FOLDER&&visible(it)&&(includeHidden||it.parent!=ARCHIVE)
            }).also{searchProjection=it}
        }
    }
    fun search(query:String,aliases:Map<String,List<String>> = emptyMap(),extended:Boolean=true):List<Entry> =
        SearchMatcher.search(query,searchEntries(),aliases,extended)
}
